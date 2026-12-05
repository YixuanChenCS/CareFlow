#include <boost/asio.hpp>
#include <array>
#include <chrono>
#include <iostream>
#include <memory>
#include <string>
#include <vector>

namespace asio = boost::asio;
using tcp = asio::ip::tcp;
using Error = boost::system::error_code;
using namespace std::chrono_literals;

// All callbacks run on one io_context thread; sessions still overlap asynchronously.
struct Backend : std::enable_shared_from_this<Backend> {
    tcp::endpoint endpoint;
    bool healthy = false;
    tcp::socket probe;
    asio::steady_timer deadline, interval;
    Backend(asio::io_context& io, tcp::endpoint ep)
        : endpoint(ep), probe(io), deadline(io), interval(io) {}
    void check() {
        probe = tcp::socket(probe.get_executor());
        deadline.expires_after(1s);
        deadline.async_wait([self = shared_from_this()](Error ec) {
            if (!ec) { Error ignored; self->probe.close(ignored); }
        });
        probe.async_connect(endpoint, [self = shared_from_this()](Error ec) {
            self->healthy = !ec;
            self->deadline.cancel();
            Error ignored;
            self->probe.close(ignored);
            self->interval.expires_after(500ms);
            self->interval.async_wait([self](Error timer_error) {
                if (!timer_error) self->check();
            });
        });
    }
};

struct Pool {
    std::vector<std::shared_ptr<Backend>> backends;
    std::size_t next = 0;
    std::vector<std::shared_ptr<Backend>> candidates() {
        std::vector<std::shared_ptr<Backend>> result;
        auto start = next;
        for (std::size_t i = 0; i < backends.size(); ++i) {
            auto index = (start + i) % backends.size();
            if (backends[index]->healthy) {
                if (result.empty()) next = (index + 1) % backends.size();
                result.push_back(backends[index]);
            }
        }
        return result;
    }
};

struct Session : std::enable_shared_from_this<Session> {
    tcp::socket client, upstream;
    asio::steady_timer connect_timeout;
    std::vector<std::shared_ptr<Backend>> candidates;
    std::array<char, 16384> request{}, response{};
    std::size_t attempt = 0;
    unsigned ended = 0;
    bool closed = false;
    Session(tcp::socket socket, Pool& pool)
        : client(std::move(socket)), upstream(client.get_executor()),
          connect_timeout(client.get_executor()), candidates(pool.candidates()) {}
    void close() {
        closed = true;
        Error ignored;
        connect_timeout.cancel();
        client.close(ignored);
        upstream.close(ignored);
    }
    void connect() {
        if (attempt == candidates.size()) { close(); return; }
        upstream = tcp::socket(client.get_executor());
        connect_timeout.expires_after(1s);
        connect_timeout.async_wait([self = shared_from_this()](Error ec) {
            if (!ec) { Error ignored; self->upstream.close(ignored); }
        });
        auto backend = candidates[attempt++];
        upstream.async_connect(backend->endpoint, [self = shared_from_this(), backend](Error ec) {
            self->connect_timeout.cancel();
            if (ec) {
                backend->healthy = false;
                self->connect();
                return;
            }
            self->relay(true);
            self->relay(false);
        });
    }
    void relay(bool outbound) {
        auto& source = outbound ? client : upstream;
        auto& buffer = outbound ? request : response;
        source.async_read_some(asio::buffer(buffer),
            [self = shared_from_this(), outbound](Error ec, std::size_t count) {
                if (self->closed) return;
                auto& destination = outbound ? self->upstream : self->client;
                if (ec == asio::error::eof) {
                    Error ignored;
                    destination.shutdown(tcp::socket::shutdown_send, ignored);
                    if (++self->ended == 2) self->close();
                    return;
                }
                if (ec) { self->close(); return; }
                auto& data = outbound ? self->request : self->response;
                // Read again only after the full write: bounded memory and backpressure.
                asio::async_write(destination, asio::buffer(data.data(), count),
                    [self, outbound](Error write_error, std::size_t) {
                        if (write_error) self->close();
                        else if (!self->closed) self->relay(outbound);
                    });
            });
    }
};

class Server {
    tcp::acceptor acceptor;
    Pool& pool;
public:
    Server(asio::io_context& io, unsigned short port, Pool& backends)
        : acceptor(io, tcp::endpoint(tcp::v4(), port)), pool(backends) { accept(); }
    void accept() {
        acceptor.async_accept([this](Error ec, tcp::socket socket) {
            if (!ec) std::make_shared<Session>(std::move(socket), pool)->connect();
            if (acceptor.is_open()) accept();
        });
    }
};

unsigned short port(const std::string& value) {
    std::size_t used = 0;
    auto parsed = std::stoul(value, &used);
    if (used != value.size() || parsed == 0 || parsed > 65535)
        throw std::invalid_argument("port must be between 1 and 65535");
    return static_cast<unsigned short>(parsed);
}

int main(int argc, char** argv) {
    try {
        if (argc < 3) throw std::invalid_argument("usage: careflow-proxy LISTEN_PORT HOST:PORT [HOST:PORT ...]");
        asio::io_context io;
        tcp::resolver resolver(io);
        Pool pool;
        for (int i = 2; i < argc; ++i) {
            std::string address(argv[i]);
            auto colon = address.rfind(':');
            if (colon == std::string::npos) throw std::invalid_argument("backend requires HOST:PORT");
            auto service = std::to_string(port(address.substr(colon + 1)));
            auto endpoints = resolver.resolve(address.substr(0, colon), service);
            pool.backends.push_back(std::make_shared<Backend>(io, endpoints.begin()->endpoint()));
        }
        for (auto& backend : pool.backends) backend->check();
        Server server(io, port(argv[1]), pool);
        asio::signal_set signals(io, SIGINT, SIGTERM);
        signals.async_wait([&io](Error, int) { io.stop(); });
        std::cout << "CareFlow TCP proxy listening on " << argv[1] << std::endl;
        io.run();
    } catch (const std::exception& error) {
        std::cerr << error.what() << '\n';
        return 1;
    }
}

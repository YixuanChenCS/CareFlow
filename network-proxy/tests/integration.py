"""Real-socket integration tests; no third-party Python dependencies."""
import concurrent.futures
import os
import socket
import socketserver
import subprocess
import sys
import threading
import time


class Handler(socketserver.BaseRequestHandler):
    def handle(self):
        try:
            data = bytearray()
            while chunk := self.request.recv(65536):
                data.extend(chunk)
            if data:
                self.request.sendall(self.server.label + data)
        except OSError:
            pass


class Backend(socketserver.ThreadingTCPServer):
    allow_reuse_address = True
    daemon_threads = True


def start(label, port=0):
    server = Backend(('127.0.0.1', port), Handler)
    server.label = label
    threading.Thread(target=server.serve_forever, daemon=True).start()
    return server


def stop(server):
    server.shutdown()
    server.server_close()


def exchange(port, payload=b'hello'):
    with socket.create_connection(('127.0.0.1', port), timeout=3) as sock:
        sock.sendall(payload)
        sock.shutdown(socket.SHUT_WR)
        result = bytearray()
        while chunk := sock.recv(65536):
            result.extend(chunk)
        assert bytes(result[1:]) == payload, 'payload corrupted or connection closed'
        return bytes(result[:1])


def eventually(check, timeout=8):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        try:
            if check():
                return
        except (OSError, AssertionError):
            pass
        time.sleep(.1)
    raise AssertionError('condition did not become true')


def main():
    binary = os.path.abspath(sys.argv[1])
    for args in ([], ['0', 'localhost:1234'], ['1234', 'localhost:65536']):
        assert subprocess.run([binary, *args], capture_output=True).returncode != 0
    first, second = start(b'A'), start(b'B')
    first_port, second_port = first.server_address[1], second.server_address[1]
    with socket.socket() as reservation:
        reservation.bind(('127.0.0.1', 0))
        listen_port = reservation.getsockname()[1]
    process = subprocess.Popen([binary, str(listen_port),
                                f'127.0.0.1:{first_port}', f'127.0.0.1:{second_port}'])
    try:
        eventually(lambda: exchange(listen_port) in (b'A', b'B'))
        eventually(lambda: {exchange(listen_port) for _ in range(6)} == {b'A', b'B'})
        labels = [exchange(listen_port) for _ in range(20)]
        assert labels.count(b'A') == labels.count(b'B') == 10
        print('PASS round-robin balancing', flush=True)
        payload = os.urandom(256 * 1024)
        with concurrent.futures.ThreadPoolExecutor(max_workers=32) as executor:
            labels = list(executor.map(lambda _: exchange(listen_port, payload), range(64)))
        assert set(labels) == {b'A', b'B'}
        print('PASS 64 concurrent sessions, binary integrity, TCP half-close', flush=True)
        stop(first)
        eventually(lambda: all(exchange(listen_port) == b'B' for _ in range(10)))
        print('PASS failed backend excluded', flush=True)
        first = start(b'A', first_port)
        eventually(lambda: {exchange(listen_port) for _ in range(10)} == {b'A', b'B'})
        print('PASS recovered backend rejoins', flush=True)
        stop(first)
        stop(second)
        time.sleep(1.2)
        with socket.create_connection(('127.0.0.1', listen_port), timeout=3) as sock:
            assert sock.recv(1) == b''
        print('PASS all backends unavailable closes connection', flush=True)
        second = start(b'B', second_port)
        eventually(lambda: exchange(listen_port) == b'B')
        print('PASS recovery after total outage', flush=True)
    finally:
        process.terminate()
        process.wait(timeout=5)
        stop(first)
        stop(second)
    assert process.returncode == 0
    print('PASS graceful process termination', flush=True)


if __name__ == '__main__':
    main()

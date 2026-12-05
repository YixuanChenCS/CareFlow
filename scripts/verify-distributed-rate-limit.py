"""Launch two actual gateway JVMs against one Redis and verify their shared token bucket."""
import concurrent.futures
import http.server
import json
import math
from pathlib import Path
import socket
import subprocess
import tempfile
import threading
import time
import urllib.error
import urllib.request
import uuid


def port():
    with socket.socket() as sock:
        sock.bind(('127.0.0.1', 0))
        return sock.getsockname()[1]


class Handler(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        self.send_response(200)
        self.end_headers()
        self.wfile.write(b'ok')
    def log_message(self, *args):
        pass


def get(port, path):
    try:
        with urllib.request.urlopen(f'http://127.0.0.1:{port}{path}', timeout=5) as response:
            return response.status
    except urllib.error.HTTPError as error:
        return error.code


def main():
    backend = http.server.ThreadingHTTPServer(('127.0.0.1', 0), Handler)
    threading.Thread(target=backend.serve_forever, daemon=True).start()
    ports = [port(), port()]
    processes = []
    logs = []
    route = 'shared-limit-' + str(uuid.uuid4())
    try:
        with tempfile.TemporaryDirectory() as temp:
            for index, listen in enumerate(ports):
                config = Path(temp) / f'gateway-{index}.properties'
                base = 'spring.cloud.gateway.server.webflux.'
                props = {'server.port':listen, 'auth.service.url':f'http://127.0.0.1:{backend.server_port}',
                         'spring.data.redis.host':'localhost','spring.data.redis.port':6379,
                         base+'routes[0].id':route, base+'routes[0].uri':f'http://127.0.0.1:{backend.server_port}',
                         base+'routes[0].predicates[0]':'Path=/probe',
                         base+'routes[0].filters[0].name':'RequestRateLimiter',
                         base+'routes[0].filters[0].args.redis-rate-limiter.replenishRate':1,
                         base+'routes[0].filters[0].args.redis-rate-limiter.burstCapacity':5,
                         base+'routes[0].filters[0].args.key-resolver':'#{@ipKeyResolver}'}
                config.write_text('\n'.join(f'{k}={v}' for k,v in props.items()))
                log = open(f'logs/rate-limit-gateway-{index}.log','w')
                logs.append(log)
                processes.append(subprocess.Popen(['java','-jar','api-gateway/target/api-gateway-0.0.1-SNAPSHOT.jar',
                                  '--spring.config.location=file:'+str(config)],stdout=log,stderr=log))
            deadline = time.monotonic()+45
            while True:
                try:
                    if all(get(p,'/not-a-route')==404 for p in ports):
                        break
                except OSError:
                    pass
                if time.monotonic()>deadline:
                    raise AssertionError('Gateway startup timed out; see logs/rate-limit-gateway-*.log')
                time.sleep(.2)
            # Warm the Redis connection and route caches, then allow the bucket to refill.
            for p in ports:
                assert get(p,'/probe')==200
            time.sleep(5)
            started=time.monotonic()
            with concurrent.futures.ThreadPoolExecutor(max_workers=20) as executor:
                results=list(executor.map(lambda i:(i%2,get(ports[i%2],'/probe')),range(20)))
            elapsed=time.monotonic()-started
            assert all(code in (200,429) for _,code in results),results
            accepted=sum(code==200 for _,code in results)
            assert elapsed<3, f'Timing window too slow for reliable limit assertion: {elapsed}'
            assert 1<=accepted<=5+math.ceil(elapsed),(accepted,elapsed,results)
            assert all(any(index==i and code==429 for index,code in results) for i in (0,1)),results
            print(f'PASS two gateway JVMs share Redis limit: {accepted}/20 accepted, {20-accepted} rejected in {elapsed:.2f}s')
    finally:
        for process in processes:process.terminate()
        for process in processes:
            try:process.wait(timeout=10)
            except subprocess.TimeoutExpired:process.kill();process.wait()
        for log in logs:log.close()
        backend.shutdown();backend.server_close()


if __name__=='__main__':
    main()

"""Verify gateway -> patient -> C++ -> gRPC billing -> PostgreSQL, plus Kafka consumption."""
import argparse
import base64
import json
import socket
import subprocess
import time
import urllib.request
import uuid
from pathlib import Path

COMPOSE = ['docker', 'compose', '-f', 'docker-compose.local.yml']


def pubsub(resource, data=None, method='POST'):
    req = urllib.request.Request('http://127.0.0.1:8085/v1/projects/careflow-local/' + resource,
                                 data=json.dumps(data).encode() if data is not None else None,
                                 headers={'Content-Type': 'application/json'}, method=method)
    with urllib.request.urlopen(req, timeout=5) as response:
        return json.load(response)


def sql(service, database, query):
    user = 'admin_user' if service == 'appointment-service-db' else 'careflow'
    return subprocess.check_output(COMPOSE + ['exec', '-T', service, 'psql', '-U', user,
                                             '-d', database, '-Atc', query], text=True).strip()


def request(path, data, token=None):
    headers = {'Content-Type': 'application/json'}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    req = urllib.request.Request('http://localhost:4004' + path,
                                 data=json.dumps(data).encode(), headers=headers)
    with urllib.request.urlopen(req, timeout=15) as response:
        return json.load(response)


def wait(check):
    deadline = time.monotonic() + 40
    while time.monotonic() < deadline:
        try:
            if check():
                return
        except Exception:
            pass
        time.sleep(.5)
    raise AssertionError('Expected state not reached')


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--restart-databases', action='store_true')
    parser.add_argument('--pubsub', action='store_true')
    args = parser.parse_args()
    def listening():
        for port in (4000, 4004, 4005, 4006, 9000, 9001):
            with socket.create_connection(('127.0.0.1', port), timeout=1):
                pass
        return True
    wait(listening)
    login = {}
    def ready():
        login.update(request('/auth/login', {'email': 'testuser@test.com', 'password': 'password123'}))
        return 'token' in login
    wait(ready)
    token = login['token']
    subscription = 'subscriptions/verification-' + str(uuid.uuid4())
    if args.pubsub:
        pubsub(subscription, {'topic': 'projects/careflow-local/topics/patient-events'}, 'PUT')
    patient = request('/api/patients', {'name': 'Flow verification', 'email': str(uuid.uuid4()) + '@example.test',
                       'address': 'Test address', 'dateOfBirth': '1995-09-09', 'registeredDate': '2026-12-04'}, token)
    patient_id = str(uuid.UUID(patient['id']))
    def persisted():
        return (sql('careflow-db', 'careflow_patient', f"SELECT count(*) FROM patient WHERE id='{patient_id}'") == '1'
                and sql('careflow-db', 'careflow_billing',
                        f"SELECT count(*) FROM billing_account WHERE patient_id='{patient_id}' AND created_by='GRPC' AND status='ACTIVE'") == '1'
                and sql('appointment-service-db', 'db', f"SELECT count(*) FROM cached_patient WHERE id='{patient_id}'") == '1'
                and sql('careflow-db', 'careflow_auth', "SELECT count(*) FROM users WHERE email='testuser@test.com'") == '1')
    wait(persisted)
    print('PASS login, patient creation, gRPC billing persistence, Kafka patient-cache consumption')
    if args.pubsub:
        event = {}
        def received():
            response = pubsub(subscription + ':pull', {'maxMessages': 100, 'returnImmediately': True})
            for item in response.get('receivedMessages', []):
                if patient_id.encode() in base64.b64decode(item['message']['data']):
                    event.update(item['message'])
                pubsub(subscription + ':acknowledge', {'ackIds': [item['ackId']]})
            return bool(event)
        try:
            wait(received)
            wait(lambda: 'PubSub processed eventId=' + event['attributes']['eventId'] in
                 Path('logs/analytics-service.log').read_text())
            print('PASS this patient event traverses Kafka -> Pub/Sub -> analytics subscriber')
        finally:
            pubsub(subscription, method='DELETE')
    if args.restart_databases:
        subprocess.run(COMPOSE + ['restart', 'careflow-db', 'appointment-service-db'], check=True)
        wait(persisted)
        print('PASS all four service databases retain records after PostgreSQL restart')


if __name__ == '__main__':
    main()

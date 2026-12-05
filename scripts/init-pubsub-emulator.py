"""Create local-only Pub/Sub resources, accepting already-existing resources."""
import json
import time
import urllib.error
import urllib.request

base = 'http://127.0.0.1:8085/v1/projects/careflow-local/'
for path, body in [('topics/patient-events', {}), ('subscriptions/analytics-events',
                   {'topic': 'projects/careflow-local/topics/patient-events', 'ackDeadlineSeconds': 30})]:
    for attempt in range(60):
        try:
            req = urllib.request.Request(base + path, data=json.dumps(body).encode(),
                                         headers={'Content-Type': 'application/json'}, method='PUT')
            with urllib.request.urlopen(req, timeout=2):
                pass
            break
        except urllib.error.HTTPError as error:
            if error.code == 409:
                break
            raise
        except urllib.error.URLError:
            if attempt == 59:
                raise
            time.sleep(1)
print('Local Pub/Sub topic and subscription ready')

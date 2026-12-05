"""Render deployable manifests without mutating checked-in templates (requires PyYAML and kubectl)."""
import argparse
from pathlib import Path
import subprocess
import yaml

p=argparse.ArgumentParser()
p.add_argument('--project',required=True)
p.add_argument('--region',default='us-central1')
p.add_argument('--tag',required=True,help='Version tag already pushed to Artifact Registry')
a=p.parse_args()
docs=list(yaml.safe_load_all(subprocess.check_output(['kubectl','kustomize','deploy/k8s'],text=True)))
for doc in docs:
    if doc['kind']=='ServiceAccount' and doc['metadata']['name']=='analytics':
        doc['metadata']['annotations']={'iam.gke.io/gcp-service-account':f'careflow-analytics@{a.project}.iam.gserviceaccount.com'}
    for container in doc.get('spec',{}).get('template',{}).get('spec',{}).get('containers',[]):
        if container['image'].startswith('careflow/'):
            name=container['image'].split('/')[1].split(':')[0]
            container['image']=f'{a.region}-docker.pkg.dev/{a.project}/careflow/{name}:{a.tag}'
        for env in container.get('env',[]):
            if env.get('value')=='REPLACE_PROJECT_ID':env['value']=a.project
output=Path('deploy/rendered');output.mkdir(exist_ok=True)
(output/'careflow.yaml').write_text(yaml.safe_dump_all(docs,sort_keys=False))
print(output/'careflow.yaml')

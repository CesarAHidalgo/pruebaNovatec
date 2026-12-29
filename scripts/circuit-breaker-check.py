"""Check a real outage; always restart this Compose project's products service."""
import json
import os
from pathlib import Path
import subprocess
import time
import urllib.error
import urllib.request
import uuid

ROOT = Path(__file__).resolve().parents[1]
PRODUCTS_URL = os.getenv('PRODUCTS_URL', 'http://localhost:8081')
APPLICATIONS_URL = os.getenv('APPLICATIONS_URL', 'http://localhost:8082')


def call(base, path, method='GET', data=None):
    request = urllib.request.Request(
        base + path, method=method,
        data=None if data is None else json.dumps(data).encode(),
        headers={'Content-Type': 'application/json'},
    )
    try:
        with urllib.request.urlopen(request, timeout=10) as response:
            return response.status, json.load(response)
    except urllib.error.HTTPError as error:
        return error.code, json.load(error)


def circuit_state():
    return call(APPLICATIONS_URL, '/actuator/info')[1]['productsCircuitBreaker']['state']


def main():
    code = 'CB_' + uuid.uuid4().hex[:8].upper()
    document = 'CB' + uuid.uuid4().hex[:8]
    status, _ = call(PRODUCTS_URL, '/api/products', 'POST', {
        'code': code, 'name': 'Circuit breaker live demo', 'type': 'CDT',
        'description': 'Datos sintéticos', 'annualRate': 1, 'minimumAmount': 0,
        'currency': 'COP', 'status': 'ACTIVE',
    })
    assert status == 201
    body = {'customerDocument': document, 'productCode': code,
            'initialAmount': 100, 'currency': 'COP'}
    status, application = call(APPLICATIONS_URL, '/api/applications', 'POST', body)
    assert status == 201
    try:
        subprocess.run(['docker', 'compose', 'stop', 'products-service'],
                       cwd=ROOT, check=True, stdout=subprocess.DEVNULL)
        for index in range(12):
            status, error = call(APPLICATIONS_URL, '/api/applications', 'POST',
                                dict(body, customerDocument=document + 'F' + str(index)))
            assert status == 503, (status, error)
            if circuit_state() == 'OPEN':
                break
        else:
            raise AssertionError('Circuit did not open')
        print('PASS: real products outage opens circuit after technical failures', flush=True)

        before = time.monotonic()
        status, error = call(APPLICATIONS_URL,
                             '/api/applications/' + application['id'] + '/approve', 'POST')
        elapsed = time.monotonic() - before
        assert status == 503 and 'suspendida' in error['detail'], (status, error)
        assert call(APPLICATIONS_URL, '/api/applications/' + application['id'])[1]['status'] == 'PENDING'
        print('PASS: open circuit rejects approval safely in %.3f seconds' % elapsed, flush=True)
    finally:
        subprocess.run(['docker', 'compose', 'start', 'products-service'],
                       cwd=ROOT, check=True, stdout=subprocess.DEVNULL)

    for _ in range(60):
        try:
            if call(PRODUCTS_URL, '/actuator/health')[0] == 200:
                break
        except (OSError, urllib.error.URLError):
            pass
        time.sleep(1)
    else:
        raise AssertionError('Products did not become healthy after restart')

    for index in range(40):
        status, response = call(APPLICATIONS_URL, '/api/applications', 'POST',
                               dict(body, customerDocument=document + 'R' + str(index)))
        assert status in (201, 503), (status, response)
        if circuit_state() == 'CLOSED':
            break
        time.sleep(1)
    else:
        raise AssertionError('Circuit did not recover')
    print('PASS: circuit admits recovery probes and returns to CLOSED', flush=True)
    print(json.dumps(call(APPLICATIONS_URL, '/actuator/info')[1]), flush=True)


if __name__ == '__main__':
    main()

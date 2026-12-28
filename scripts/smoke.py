"""Acceptance checks against both running services; standard library only."""
import concurrent.futures
import json
import os
import time
import urllib.error
import urllib.request
import uuid

PRODUCTS = os.getenv("PRODUCTS_URL", "http://localhost:8081")
APPLICATIONS = os.getenv("APPLICATIONS_URL", "http://localhost:8082")
RUN = uuid.uuid4().hex[:10].upper()
CODE = "SMOKE_" + RUN
checks = 0


def request(base, method, path, data=None, expected=200):
    payload = None if data is None else json.dumps(data).encode()
    req = urllib.request.Request(base + path, data=payload, method=method,
                                 headers={"Content-Type": "application/json", "X-Correlation-ID": "smoke-" + RUN})
    try:
        with urllib.request.urlopen(req, timeout=10) as response:
            status, body = response.status, response.read()
    except urllib.error.HTTPError as error:
        status, body = error.code, error.read()
    result = json.loads(body) if body else None
    assert status == expected, f"{method} {path}: expected {expected}, got {status}: {result}"
    return result


def check(name):
    global checks
    checks += 1
    print(f"PASS {checks:02d}: {name}", flush=True)


def create_application(customer, **overrides):
    body = {"customerDocument": customer + RUN, "productCode": CODE, "initialAmount": 100, "currency": "COP"}
    body.update(overrides)
    return request(APPLICATIONS, "POST", "/api/applications", body, 201)


def main():
    for base in [PRODUCTS, APPLICATIONS]:
        for attempt in range(60):
            try:
                if request(base, "GET", "/actuator/health")["status"] == "UP":
                    break
            except (OSError, AssertionError):
                if attempt == 59:
                    raise
                time.sleep(2)
    check("both services healthy")
    product = {"code": CODE, "name": "Ahorro de prueba", "type": "SAVINGS_ACCOUNT", "description": "Prueba automática",
               "annualRate": 5, "minimumAmount": 100, "currency": "COP", "status": "ACTIVE"}
    request(PRODUCTS, "POST", "/api/products", product, 201)
    check("create product")
    request(PRODUCTS, "POST", "/api/products", product, 409)
    check("unique code")
    assert request(PRODUCTS, "GET", "/api/products/" + CODE)["code"] == CODE
    check("lookup by code")
    invalid = dict(product, code="INVALID_" + RUN, type="CREDIT_CARD", currency="USD")
    request(PRODUCTS, "POST", "/api/products", invalid, 422)
    check("USD restriction")
    request(PRODUCTS, "POST", "/api/products", dict(product, code="RATE_" + RUN, annualRate=101), 400)
    request(PRODUCTS, "POST", "/api/products", dict(product, code="MIN_" + RUN, minimumAmount=-1), 400)
    check("rate and amount validation")
    filtered = request(PRODUCTS, "GET", "/api/products?type=SAVINGS_ACCOUNT&minRate=5&maxRate=5&size=1")
    assert len(filtered["content"]) == 1 and filtered["totalElements"] >= 1
    check("filters and pagination")
    request(PRODUCTS, "PUT", "/api/products/" + CODE, dict(product, code="OTHER_" + RUN), 409)
    request(PRODUCTS, "PUT", "/api/products/" + CODE, dict(product, name="Nombre actualizado"))
    check("update with immutable code")
    pending = create_application("111")
    assert pending["status"] == "PENDING"
    check("valid request pending at exact minimum")
    request(APPLICATIONS, "POST", "/api/applications", {"customerDocument": "111" + RUN, "productCode": CODE, "initialAmount": 100, "currency": "COP"}, 409)
    check("duplicate pending blocked")
    for customer, overrides, reason in [
        ("222", {"initialAmount": 99}, "monto"),
        ("333", {"currency": "USD"}, "moneda"),
        ("444", {"productCode": "ABSENT_" + RUN}, "no encontrado")]:
        rejected = create_application(customer, **overrides)
        assert rejected["status"] == "REJECTED" and reason in rejected["rejectionReason"]
        request(APPLICATIONS, "POST", f'/api/applications/{rejected["id"]}/approve', expected=409)
    check("business rejections persisted with reasons; cannot approve")
    approved = create_application("555")
    request(APPLICATIONS, "POST", f'/api/applications/{approved["id"]}/approve')
    request(APPLICATIONS, "POST", f'/api/applications/{approved["id"]}/approve', expected=409)
    check("approve pending only")
    listed = request(APPLICATIONS, "GET", "/api/applications?customerDocument=111" + RUN)
    assert listed["totalElements"] == 1 and listed["content"][0]["id"] == pending["id"]
    check("list by customer")
    def simultaneous(_):
        try:
            create_application("666")
            return "created"
        except AssertionError as error:
            if "got 409" in str(error):
                return "conflict"
            raise
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
        assert sorted(pool.map(simultaneous, range(2))) == ["conflict", "created"]
    check("concurrent duplicate requests")
    request(PRODUCTS, "PATCH", f"/api/products/{CODE}/status", {"status": "INACTIVE"})
    for attempt in range(40):
        updated = request(APPLICATIONS, "GET", f'/api/applications/{pending["id"]}')
        if updated["status"] == "REJECTED":
            assert updated["rejectionReason"] == "producto desactivado"
            break
        time.sleep(0.5)
    else:
        raise AssertionError("Deactivation event did not reject the pending application")
    assert request(APPLICATIONS, "GET", f'/api/applications/{approved["id"]}')["status"] == "APPROVED"
    check("real RabbitMQ event rejects pending and preserves approved")
    assert create_application("777")["status"] == "REJECTED"
    request(PRODUCTS, "PUT", "/api/products/" + CODE, product, 409)
    check("inactive product blocks opening and updates")
    request(PRODUCTS, "PATCH", f"/api/products/{CODE}/status", {"status": "ACTIVE"})
    assert create_application("111")["status"] == "PENDING"
    check("reactivation allows a new pending request")
    print(f"\n{checks} acceptance checks passed. Run: {RUN}", flush=True)


if __name__ == "__main__":
    main()

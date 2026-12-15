"""테스트용 DRAFT 발주를 실제로 확정하고 작성자의 알림함에서 자동 발송 결과를 확인한다."""
import argparse
import json
import os
import time
from urllib.parse import quote
from urllib.request import Request, urlopen


def call(url, token, body=None):
    headers = {"Authorization": "Bearer " + token}
    payload = None
    if body is not None:
        headers["Content-Type"] = "application/json"
        payload = json.dumps(body).encode()
    with urlopen(Request(url, data=payload, headers=headers), timeout=10) as response:
        result = json.load(response)
    if result["success"] is not True:
        raise RuntimeError("API 요청 실패")
    return result["data"]


def count_receipts(gateway, recipient, order):
    count = 0
    page = 0
    while True:
        inbox = call(f"{gateway}/api/v1/notifications?size=100&page={page}", recipient)
        count += sum(row["type"] == "PO_CONFIRMED" and row["sourceType"] == "PO"
                     and row["sourceId"] == order["poNumber"]
                     and row["recipientEmployeeNumber"] == order["createdBy"]
                     for row in inbox["content"])
        page += 1
        if page >= inbox["totalPages"]:
            return count


def verify(number):
    gateway = os.getenv("GATEWAY_URL", "http://127.0.0.1:8080").rstrip("/")
    procurement = os.getenv("PROCUREMENT_URL", gateway).rstrip("/")
    approver = os.environ["BUYER_TOKEN"]
    recipient = os.environ["RECIPIENT_TOKEN"]
    url = f"{procurement}/api/v1/purchase-orders/{quote(number, safe='')}"
    order = call(url, approver)
    if order["poNumber"] != number or order["status"] != "DRAFT":
        raise RuntimeError("확정하지 않은 테스트 발주를 지정하세요.")
    if count_receipts(gateway, recipient, order):
        raise RuntimeError("확정 전부터 같은 발주 알림이 존재합니다.")

    confirmed = call(url + "/confirm", approver, {"version": order["version"]})
    if confirmed["poNumber"] != number or confirmed["status"] != "CONFIRMED":
        raise RuntimeError("발주 확정 실패")

    deadline = time.monotonic() + 30
    while True:
        count = count_receipts(gateway, recipient, order)
        if count == 1:
            print(f"{number} 확정 후 작성자 알림함에서 PO_CONFIRMED 한 건 확인")
            return
        if count > 1 or time.monotonic() >= deadline:
            raise RuntimeError(f"{number} 확정 후 작성자 알림 {count}건")
        time.sleep(1)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("po_number", help="확정할 테스트용 DRAFT 발주번호")
    verify(parser.parse_args().po_number)

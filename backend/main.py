import os
import secrets
import string
from datetime import datetime, timedelta, timezone

from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel

app = FastAPI(title="SAFA TV Subscription API")

ADMIN_ID = os.getenv("ADMIN_TELEGRAM_ID", "")
DATABASE_URL = os.getenv("DATABASE_URL", "")

# نسخه اولیه API؛ برای استفاده واقعی باید دیتابیس دائمی متصل شود.
subscriptions = {}

class ActivationRequest(BaseModel):
    code: str
    device_id: str

class IssueRequest(BaseModel):
    telegram_id: str

def new_code():
    alphabet = string.ascii_uppercase + string.digits
    return "-".join(
        "".join(secrets.choice(alphabet) for _ in range(4))
        for _ in range(3)
    )

@app.get("/")
def home():
    return {"service": "SAFA TV API", "status": "online"}

@app.post("/admin/issue")
def issue_subscription(
    request: IssueRequest,
    x_admin_key: str = Header(default="")
):
    if not ADMIN_ID or x_admin_key != ADMIN_ID:
        raise HTTPException(403, "Admin access denied")

    code = new_code()
    subscriptions[code] = {
        "telegram_id": request.telegram_id,
        "device_id": None,
        "expires": datetime.now(timezone.utc) + timedelta(days=30),
    }
    return {"code": code, "days": 30}

@app.post("/activate")
def activate(request: ActivationRequest):
    item = subscriptions.get(request.code)

    if not item:
        raise HTTPException(404, "Invalid code")

    if datetime.now(timezone.utc) >= item["expires"]:
        del subscriptions[request.code]
        raise HTTPException(403, "Subscription expired")

    if item["device_id"] is None:
        item["device_id"] = request.device_id
    elif item["device_id"] != request.device_id:
        raise HTTPException(403, "Code belongs to another device")

    return {
        "active": True,
        "expires": item["expires"].isoformat()
    }

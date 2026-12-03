
from fastapi import FastAPI

app = FastAPI(title="SAFA TV Subscription API")


@app.get("/")
def home():
    return {
        "service": "SAFA TV API",
        "status": "online"
    }


@app.get("/health")
def health():
    return {"status": "ok"}

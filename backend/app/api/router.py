from fastapi import APIRouter

router = APIRouter()


@router.get("/health", tags=["health"])
def health():
    """Liveness only; this endpoint does not check the database."""
    return {"status": "ok"}

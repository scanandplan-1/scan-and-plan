import io

from fastapi import HTTPException


def fail(status, msg):
    raise HTTPException(status, msg)


def _prepare_image(raw: bytes):
    from PIL import Image, ImageOps, UnidentifiedImageError

    try:
        im = Image.open(io.BytesIO(raw))
        if im.format not in ("JPEG", "PNG", "WEBP"):
            fail(415, "Выберите JPEG, PNG или WebP")
        if im.width * im.height > 20000000:
            fail(413, "Фото больше 20 Мп")
        im = ImageOps.exif_transpose(im).convert("RGB")
        im.thumbnail((1600, 1600))
    except (UnidentifiedImageError, OSError):
        fail(422, "Фото не читается")
    return im

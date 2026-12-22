import io
from functools import lru_cache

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


@lru_cache(maxsize=1)
def model():
    from rembg import new_session

    return new_session("isnet-general-use")


def cut(raw: bytes) -> bytes:
    """Remove the background from an image and return transparent PNG bytes."""
    im = _prepare_image(raw)

    from rembg import remove

    out = io.BytesIO()
    mask = remove(im, session=model(), only_mask=True).convert("L")
    histogram = mask.histogram()
    pixels = im.width * im.height
    if sum(histogram[210:]) < pixels * 0.008 or sum(histogram[:51]) < pixels * 0.005:
        fail(422, "Не удалось выделить вещь. Выделите её на фото или выберите другой снимок")
    # Keep only a narrow antialiasing band along the silhouette.
    mask = mask.point(lambda value: max(0, min(255, (value - 140) * 12)))
    bounds = mask.getbbox()
    pad = max(3, round(max(bounds[2] - bounds[0], bounds[3] - bounds[1]) * 0.035))
    box = (
        max(0, bounds[0] - pad),
        max(0, bounds[1] - pad),
        min(im.width, bounds[2] + pad),
        min(im.height, bounds[3] + pad),
    )
    im.putalpha(mask)
    im.crop(box).save(out, "PNG")
    return out.getvalue()

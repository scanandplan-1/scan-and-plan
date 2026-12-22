import io
import os
from pathlib import Path

import pytest
from fastapi import HTTPException
from PIL import Image

from app.modules.image_processing.service import _prepare_image, cut


def image_bytes(format, size=(24, 16), **options):
    out = io.BytesIO()
    Image.new("RGB", size, "red").save(out, format, **options)
    return out.getvalue()


@pytest.mark.parametrize("format", ["JPEG", "PNG", "WEBP"])
def test_prepare_supported_formats(format):
    image = _prepare_image(image_bytes(format))
    assert image.mode == "RGB"
    assert image.size == (24, 16)


def test_prepare_applies_exif_orientation():
    exif = Image.Exif()
    exif[274] = 6
    image = _prepare_image(image_bytes("JPEG", size=(40, 20), exif=exif))
    assert image.size == (20, 40)
    assert 274 not in image.getexif()


def test_prepare_limits_resolution_preserving_aspect_ratio():
    image = _prepare_image(image_bytes("PNG", size=(3200, 1600)))
    assert image.size == (1600, 800)


@pytest.mark.parametrize("raw", [b"not an image", b""])
def test_cut_rejects_unreadable_images(raw):
    with pytest.raises(HTTPException) as error:
        cut(raw)
    assert error.value.status_code == 422
    assert error.value.detail == "Фото не читается"


def test_cut_rejects_unsupported_format():
    with pytest.raises(HTTPException) as error:
        cut(image_bytes("GIF"))
    assert error.value.status_code == 415


def test_cut_rejects_over_twenty_megapixels():
    with pytest.raises(HTTPException) as error:
        cut(image_bytes("PNG", size=(5001, 4000)))
    assert error.value.status_code == 413


def test_cut_real_photo():
    # The mobile asset belongs to another module. Before it lands on main,
    # supply a temporary copy from the MVP via SCAN_EXAMPLE_PATH.
    default_path = Path(__file__).resolve().parents[2] / "mobile/assets/scan-example.webp"
    configured_path = os.environ.get("SCAN_EXAMPLE_PATH")
    photo = Path(configured_path) if configured_path else default_path
    if not configured_path and not photo.is_file():
        pytest.skip("Set SCAN_EXAMPLE_PATH to the MVP scan-example.webp")

    raw = photo.read_bytes()
    prepared = _prepare_image(raw)
    png = cut(raw)  # Actual rembg inference; no mocks or substitute mask.
    assert isinstance(png, bytes)
    with Image.open(io.BytesIO(png)) as image:
        assert image.format == "PNG"
        assert image.mode == "RGBA"
        assert image.getchannel("A").getextrema() == (0, 255)
        assert image.width <= prepared.width
        assert image.height <= prepared.height
        assert image.width * image.height < prepared.width * prepared.height

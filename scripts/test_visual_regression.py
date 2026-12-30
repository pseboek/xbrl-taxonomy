import unittest
from contextlib import redirect_stdout
from io import StringIO
from pathlib import Path
from tempfile import TemporaryDirectory

from PIL import Image

from visual_regression import compare


class ScreenshotTests(unittest.TestCase):
    def setUp(self):
        root = Path(self.enterContext(TemporaryDirectory()))
        self.enterContext(redirect_stdout(StringIO()))
        self.baseline = root / "page.png"
        self.failures = root / "differences"
        self.actual = Image.new("RGB", (100, 100), "white")

    def test_missing_or_resized_baseline_fails_without_replacing_it(self):
        self.assertFalse(compare(self.actual, self.baseline, self.failures))
        self.assertFalse(self.baseline.exists())
        self.actual.resize((100, 99)).save(self.baseline)
        self.assertFalse(compare(self.actual, self.baseline, self.failures))
        with Image.open(self.failures / "expected.png") as image:
            self.assertEqual(image.size, (100, 99))

    def test_only_significant_channel_changes_above_tolerance_produce_a_diff(self):
        self.actual.save(self.baseline)
        self.actual.paste((223, 255, 255), (0, 0, 100, 100))
        self.actual.paste((255, 222, 255), (0, 0, 30, 1))
        self.assertTrue(compare(self.actual, self.baseline, self.failures))
        self.assertFalse(self.failures.exists())
        self.actual.putpixel((30, 0), (255, 255, 222))
        self.assertFalse(compare(self.actual, self.baseline, self.failures))
        with Image.open(self.failures / "diff.png") as diff:
            self.assertNotEqual(diff.getpixel((30, 0)), diff.getpixel((31, 0)))

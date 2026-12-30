import unittest

from playwright.sync_api import sync_playwright

from export_oim import explorer


class ExplorerTest(unittest.TestCase):
    def test_filter_and_literal_markup(self):
        html = explorer({
            "first": {"dimensions": {"concept": "esrs:Energy", "unit": "utr:MWh"}, "value": "15"},
            "second": {"dimensions": {"concept": "esrs:Text"}, "value": "</script><b>Example</b>"},
        })
        with sync_playwright() as playwright:
            browser = playwright.chromium.launch()
            try:
                page = browser.new_page()
                page.set_content(html)
                self.assertEqual(page.locator("tbody tr").count(), 2)
                page.get_by_role("searchbox").fill("example")
                self.assertIn("</script><b>Example</b>", page.locator("tbody").inner_text())
                page.get_by_role("combobox").select_option("utr:MWh")
                self.assertEqual(page.locator("tbody tr").count(), 0)
                page.get_by_role("searchbox").fill("")
                self.assertEqual(page.locator("tbody tr").count(), 1)
            finally:
                browser.close()


if __name__ == "__main__":
    unittest.main()

import unittest

from run import findings


class AssuranceTests(unittest.TestCase):
    def test_structured_warning_is_not_an_error(self):
        log = {"log": [{"code": "rule:1", "level": "warning", "refs": [{"sourceLine": 12}],
                        "message": {"text": "error margin"}}]}
        row = findings(log, "XBRL")[0]
        self.assertEqual(("WARNING", "rule:1", 12), (row["level"], row["code"], row["refs"][0]["sourceLine"]))

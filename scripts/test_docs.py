"""A developer's ignored downloads must not hide broken links in CI."""

import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import check_docs


class DocumentationTests(unittest.TestCase):
    def test_only_tracked_files_and_their_directories_are_linkable(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp).resolve()
            (root / "data").mkdir()
            (root / "data" / "example file.xml").touch()
            (root / "data" / "cached.xml").touch()
            doc = root / "README.md"
            doc.write_text("[dir](data/) [ok](data/example%20file.xml) [bad](data/cached.xml)", "utf8")
            index = b"README.md\0data/example file.xml\0"
            with patch.object(check_docs, "ROOT", root), patch.object(check_docs.subprocess, "check_output", return_value=index):
                with self.assertRaises(SystemExit) as failure:
                    check_docs.main()
                self.assertEqual("README.md:1: missing or untracked target data/cached.xml", str(failure.exception))

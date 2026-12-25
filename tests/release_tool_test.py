#!/usr/bin/env python3
"""Offline checks for the release tooling and the DPAPI token store."""

import os
import sys
import tempfile
import unittest
from unittest import mock
from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))

import release_github
import signing_store
import token_store


class ReleaseToolTest(unittest.TestCase):
    def test_version_properties_is_single_source(self):
        name, code, apk_name = release_github.read_version_config()
        self.assertEqual(apk_name, "shoujie-" + name + ".apk")
        self.assertGreater(code, 0)

    def test_every_current_version_changelog_section_is_present(self):
        name = release_github.read_version_config()[0]
        for language in ("zh", "en"):
            notes = release_github.notes_from_changelog(
                ROOT / "src" / "main" / "assets" / ("changelog_" + language + ".txt"),
                name,
            )
            self.assertTrue(notes)
            self.assertNotIn("\nv3.", notes)

    @unittest.skipUnless(os.name == "nt", "Windows DPAPI only")
    def test_dpapi_token_roundtrip_never_writes_plaintext(self):
        token = "ghp_unit_test_sentinel_0123456789"
        old_override = os.environ.get("SHOUJIE_TOKEN_STORE")
        try:
            with tempfile.TemporaryDirectory(prefix="shoujie-token-test-") as folder:
                target = Path(folder) / "nested" / "github_token.dpapi"
                os.environ["SHOUJIE_TOKEN_STORE"] = str(target)
                self.assertIsNone(token_store.load_token())
                self.assertFalse(token_store.delete_token())
                self.assertEqual(token_store.save_token(token), target)
                raw = target.read_bytes()
                self.assertTrue(raw.startswith(b"SJDPAPI1\n"))
                self.assertNotIn(token.encode("utf-8"), raw)
                self.assertEqual(token_store.load_token(), token)
                # Saving again must replace atomically without leaving a temp file.
                token_store.save_token(token + "_rotated")
                self.assertEqual(token_store.load_token(), token + "_rotated")
                self.assertFalse(target.with_name(target.name + ".tmp").exists())
                self.assertTrue(token_store.delete_token())
                self.assertFalse(target.exists())
                self.assertFalse(token_store.delete_token())
                self.assertIsNone(token_store.load_token())
        finally:
            if old_override is None:
                os.environ.pop("SHOUJIE_TOKEN_STORE", None)
            else:
                os.environ["SHOUJIE_TOKEN_STORE"] = old_override

    @unittest.skipUnless(os.name == "nt", "Windows DPAPI only")
    def test_dpapi_rejects_corruption_and_empty_tokens(self):
        old_override = os.environ.get("SHOUJIE_TOKEN_STORE")
        try:
            with tempfile.TemporaryDirectory(prefix="shoujie-token-test-") as folder:
                target = Path(folder) / "github_token.dpapi"
                os.environ["SHOUJIE_TOKEN_STORE"] = str(target)
                target.write_bytes(b"SJDPAPI1\nnot ciphertext")
                with self.assertRaises(token_store.TokenStoreError):
                    token_store.load_token()
                target.write_bytes(b"plain text token that must never be accepted")
                with self.assertRaises(token_store.TokenStoreError):
                    token_store.load_token()
                with self.assertRaises(token_store.TokenStoreError):
                    token_store.save_token("")
                with self.assertRaises(token_store.TokenStoreError):
                    token_store.save_token("a\nb")
        finally:
            if old_override is None:
                os.environ.pop("SHOUJIE_TOKEN_STORE", None)
            else:
                os.environ["SHOUJIE_TOKEN_STORE"] = old_override


    @unittest.skipUnless(os.name == "nt", "Windows DPAPI only")
    def test_dpapi_signing_password_roundtrip_never_writes_plaintext(self):
        password = "Sh0ujie_signing_sentinel_0123456789!"
        old_override = os.environ.get("SHOUJIE_SIGNING_STORE")
        try:
            with tempfile.TemporaryDirectory(prefix="shoujie-signing-test-") as folder:
                target = Path(folder) / "nested" / "signing.dpapi"
                os.environ["SHOUJIE_SIGNING_STORE"] = str(target)
                self.assertIsNone(signing_store.load_password())
                self.assertFalse(signing_store.delete_password())
                self.assertEqual(signing_store.save_password(password), target)
                raw = target.read_bytes()
                self.assertTrue(raw.startswith(b"SJDPAPI1\n"))
                self.assertNotIn(password.encode("utf-8"), raw)
                self.assertEqual(signing_store.load_password(), password)
                signing_store.save_password(password + "_rotated")
                self.assertEqual(signing_store.load_password(), password + "_rotated")
                self.assertFalse(target.with_name(target.name + ".tmp").exists())
                self.assertTrue(signing_store.delete_password())
                self.assertFalse(target.exists())
                self.assertFalse(signing_store.delete_password())
                self.assertIsNone(signing_store.load_password())
        finally:
            if old_override is None:
                os.environ.pop("SHOUJIE_SIGNING_STORE", None)
            else:
                os.environ["SHOUJIE_SIGNING_STORE"] = old_override

    @unittest.skipUnless(os.name == "nt", "Windows DPAPI only")
    def test_dpapi_signing_password_rejects_corruption_and_empty_values(self):
        old_override = os.environ.get("SHOUJIE_SIGNING_STORE")
        try:
            with tempfile.TemporaryDirectory(prefix="shoujie-signing-test-") as folder:
                target = Path(folder) / "signing.dpapi"
                os.environ["SHOUJIE_SIGNING_STORE"] = str(target)
                target.write_bytes(b"SJDPAPI1\nnot ciphertext")
                with self.assertRaises(signing_store.SigningStoreError):
                    signing_store.load_password()
                target.write_bytes(b"plain text password that must never be accepted")
                with self.assertRaises(signing_store.SigningStoreError):
                    signing_store.load_password()
                with self.assertRaises(signing_store.SigningStoreError):
                    signing_store.save_password("")
                with self.assertRaises(signing_store.SigningStoreError):
                    signing_store.save_password("  ")
                with self.assertRaises(signing_store.SigningStoreError):
                    signing_store.save_password("a\nb")
        finally:
            if old_override is None:
                os.environ.pop("SHOUJIE_SIGNING_STORE", None)
            else:
                os.environ["SHOUJIE_SIGNING_STORE"] = old_override


class ReleaseSourceGuardTest(unittest.TestCase):
    COMMIT = "0123456789abcdef0123456789abcdef01234567"

    def test_local_source_commit_requires_a_clean_tracked_worktree(self):
        with mock.patch.object(
            release_github, "run_git", side_effect=[self.COMMIT, ""]
        ):
            self.assertEqual(release_github.local_source_commit(), self.COMMIT)
        with mock.patch.object(
            release_github, "run_git", side_effect=[self.COMMIT, " M README.md\n"]
        ):
            with self.assertRaisesRegex(release_github.ReleaseError, "uncommitted tracked changes"):
                release_github.local_source_commit()
        with mock.patch.object(release_github, "run_git", return_value="not-a-commit"):
            with self.assertRaisesRegex(release_github.ReleaseError, "local git HEAD"):
                release_github.local_source_commit()

    def test_remote_tag_commit_dereferences_annotated_tags(self):
        with mock.patch.object(
            release_github,
            "api_call",
            return_value=(200, {"object": {"type": "commit", "sha": self.COMMIT}}),
        ):
            self.assertEqual(
                release_github.remote_tag_commit("o", "r", "t", "v1"), self.COMMIT
            )
        responses = [
            (200, {"object": {"type": "tag", "sha": "tag-object"}}),
            (200, {"object": {"type": "commit", "sha": self.COMMIT}}),
        ]
        with mock.patch.object(
            release_github, "api_call", side_effect=responses
        ) as api:
            self.assertEqual(
                release_github.remote_tag_commit("o", "r", "t", "v1"), self.COMMIT
            )
            self.assertIn("/git/tags/tag-object", api.call_args_list[1].args[1])
        with mock.patch.object(
            release_github,
            "api_call",
            return_value=(200, {"object": {"type": "blob", "sha": self.COMMIT}}),
        ):
            with self.assertRaisesRegex(release_github.ReleaseError, "does not point directly"):
                release_github.remote_tag_commit("o", "r", "t", "v1")

    def test_remote_branch_head_rejects_an_unreadable_sha(self):
        with mock.patch.object(
            release_github, "api_call", return_value=(200, {"sha": self.COMMIT.upper()})
        ):
            self.assertEqual(
                release_github.remote_branch_head("o", "r", "t", "main"), self.COMMIT
            )
        with mock.patch.object(
            release_github, "api_call", return_value=(200, {"sha": ""})
        ):
            with self.assertRaisesRegex(release_github.ReleaseError, "remote branch head"):
                release_github.remote_branch_head("o", "r", "t", "main")


if __name__ == "__main__":
    unittest.main(verbosity=2)

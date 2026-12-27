#!/usr/bin/env python3
"""The Discord release messages (.github/scripts/discord_release_announce.py), sent to a stand-in for
Discord on this computer: nothing leaves it. Run: python3 tests/discord/announce_test.py"""
import contextlib
import http.server
import importlib.util
import io
import json
import os
import re
import tempfile
import threading
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location("announce", os.path.join(HERE, "../../.github/scripts/discord_release_announce.py"))
A = importlib.util.module_from_spec(spec)
spec.loader.exec_module(A)

BODY = """## CTR port 9.9.9

Intro.

### What's new
- **Panel.** New. @everyone

### Install
- Open the app.

### Testing status
One phone.

### Known limitations
- **60 FPS** is experimental.
- No online play.

### Feedback
- Forms.

---

<div dir="rtl">

## \u200fCTR port 9.9.9 \u0628\u0627\u0644\u0639\u0631\u0628\u064a\u0629

### Known limitations
- \u0642\u064a\u062f
"""
RELEASE = {"tag_name": "v9.9.9", "name": "CTR port 9.9.9", "html_url": "https://github.com/o/r/releases/tag/v9.9.9", "body": BODY,
           "published_at": "2026-12-25T01:34:02Z", "assets": [{"name": "a.apk", "size": 10, "browser_download_url": "https://github.com/a.apk"}]}
HOOK = "https://discord.com/api/webhooks/1/secret-token"


class Discord(http.server.BaseHTTPRequestHandler):
    answers, got = [], []

    def do_POST(self):
        Discord.got.append((self.path, json.loads(self.rfile.read(int(self.headers["Content-Length"])))))
        code, text = Discord.answers.pop(0) if Discord.answers else (200, '{"id": "7"}')
        self.send_response(code)
        self.end_headers()
        self.wfile.write(text.encode())

    def log_message(self, *a):
        pass


class Messages(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), Discord)
        threading.Thread(target=cls.server.serve_forever, daemon=True).start()
        cls.real_post = staticmethod(A.post)

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()

    def run_it(self, kind, release=None, hook=HOOK, answers=(), **env):
        """main() as the workflow runs it. Returns (exit code, log, messages Discord got, posted)."""
        Discord.answers, Discord.got = list(answers), []
        local = "http://127.0.0.1:%d/hook" % self.server.server_port
        A.post = lambda webhook, payload, buttons: self.real_post(local, payload, buttons)
        with tempfile.TemporaryDirectory() as d:
            event, out = os.path.join(d, "event.json"), os.path.join(d, "out")
            with open(event, "w", encoding="utf-8") as f:
                json.dump({"release": release or RELEASE}, f)
            new = {"GITHUB_EVENT_PATH": event, "GITHUB_REPOSITORY": "o/r", "GITHUB_OUTPUT": out, "MESSAGE": kind, "DISCORD_RELEASE_WEBHOOK": hook, **env}
            old = dict(os.environ)
            os.environ.update(new)
            said, code = io.StringIO(), 0
            try:
                with contextlib.redirect_stdout(said):
                    A.main()
            except SystemExit as e:
                code = e.code
            finally:
                os.environ.clear()
                os.environ.update(old)
                A.post = self.real_post
            posted = False
            if os.path.exists(out):
                with open(out, encoding="utf-8") as f:
                    posted = "posted=true" in f.read()
        self.assertNotIn("secret-token", said.getvalue())
        return code, said.getvalue(), [m for _, m in Discord.got], posted

    def test_announcement_is_as_before(self):
        code, _, got, posted = self.run_it("announcement")
        self.assertEqual((code, len(got), posted), (0, 1, True))
        text = got[0]["embeds"][0]["description"]
        self.assertIn("**What's new**", text)
        self.assertIn("**Install**", text)
        self.assertNotIn("Known limitations", text)
        self.assertEqual(self.run_it("")[2], got)  # MESSAGE not set

    def test_release_notes(self):
        _, _, got, posted = self.run_it("release-notes")
        text = got[0]["embeds"][0]["description"]
        self.assertTrue(posted)
        self.assertIn("**What's new**", text)
        self.assertIn("One phone.", text)
        self.assertNotIn("Open the app", text)

    def test_known_issues(self):
        _, _, got, posted = self.run_it("known-issues")
        self.assertTrue(posted)
        self.assertEqual(got[0]["embeds"][0]["description"], "- **60 FPS** is experimental.\n- No online play.")
        self.assertEqual(got[0]["components"][0]["components"][0]["url"], "https://github.com/o/r/issues/new/choose")

    def test_no_known_issues_section(self):
        code, _, got, posted = self.run_it("known-issues", {**RELEASE, "body": "### What's new\n- x"})
        self.assertEqual((code, got, posted), (0, [], False))

    def test_project_update(self):
        body = BODY.replace("One phone.", "One phone.\n- **Speed:** 30 FPS.\n- **Not tested:** other phones. A real gamepad.").replace(
            "New. @everyone", "It is new. More words. [Guide](https://x/y)")
        _, _, got, posted = self.run_it("project-update", {**RELEASE, "body": body})
        self.assertTrue(posted)
        self.assertEqual(got[0]["embeds"][0]["description"],
                         "**What changed**\n- **Panel.** It is new. More words. [Guide](https://x/y)\n\n**Not tested yet, your results help**\n- Other phones. A real gamepad.")
        self.assertNotIn("Not tested yet", self.run_it("project-update")[2][0]["embeds"][0]["description"])

    def test_project_update_is_for_stable_releases(self):
        for release in ({**RELEASE, "tag_name": "v9.9.9-beta.1"}, {**RELEASE, "prerelease": True}, {**RELEASE, "body": "Text only."}):
            self.assertEqual(self.run_it("project-update", release)[::2], (0, []))

    def test_english_only_and_nobody_is_pinged(self):
        for kind in ("announcement", "release-notes", "known-issues", "project-update"):
            m = self.run_it(kind)[2][0]
            self.assertIsNone(re.search("[\u0621-\u064a]", json.dumps(m, ensure_ascii=False)), kind)
            self.assertNotIn("@everyone", json.dumps(m, ensure_ascii=False))
            self.assertEqual(m["allowed_mentions"], {"parse": []})

    def test_long_notes_fit(self):
        long = BODY.replace("- No online play.", "- line of text\n" * 900).replace("One phone.", "- line of text\n" * 900).replace("- Open the app.", "- line of text\n" * 900)
        for kind in ("announcement", "release-notes", "known-issues"):
            e = self.run_it(kind, {**RELEASE, "body": long})[2][0]["embeds"][0]
            self.assertLessEqual(len(e["description"]), 4096)
            self.assertIn(RELEASE["html_url"], e["description"])

    def test_missing_secret(self):
        code, said, got, posted = self.run_it("known-issues", hook="", WEBHOOK_OPTIONAL="1", WEBHOOK_SECRET_NAME="DISCORD_KNOWN_ISSUES_WEBHOOK")
        self.assertEqual((code, got, posted), (0, [], False))
        self.assertIn("DISCORD_KNOWN_ISSUES_WEBHOOK", said)
        self.assertEqual(self.run_it("announcement", hook="", WEBHOOK_OPTIONAL="0")[0], 1)

    def test_refused(self):
        self.assertEqual(self.run_it("release-notes", hook="https://example.com/api/webhooks/1/secret-token")[0], 1)
        code, _, got, posted = self.run_it("release-notes", answers=[(404, "{}")])
        self.assertEqual((code, len(got), posted), (1, 1, False))
        code, _, got, posted = self.run_it("release-notes", answers=[(400, "{}")])  # the buttons are refused: once more without them
        self.assertEqual((code, len(got), "components" in got[1], posted), (0, 2, False, True))
        code, _, got, _ = self.run_it("release-notes", answers=[(429, '{"retry_after": 0.01}')])
        self.assertEqual((code, len(got)), (0, 2))
        self.assertEqual(self.run_it("wrong")[0], 1)

    def test_the_quiet_release(self):
        """v1.4.0-beta.1 posts nothing: the only job of the workflow leaves out that tag, and no other."""
        with open(os.path.join(HERE, "../../.github/workflows/discord-release-announcement.yml"), encoding="utf-8") as f:
            jobs = f.read().split("\njobs:\n")[1]
        self.assertEqual(re.findall(r"^  (\w[\w-]*):", jobs, flags=re.M), ["announce"])
        self.assertEqual(re.findall(r"^    if: (.*)$", jobs, flags=re.M),
                         ["github.event.release.draft == false && github.event.release.tag_name != 'v1.4.0-beta.1'"])

    def test_a_draft_is_not_posted(self):
        self.assertEqual(self.run_it("release-notes", {**RELEASE, "draft": True})[2], [])


if __name__ == "__main__":
    unittest.main()

#!/usr/bin/env python3
"""Post a GitHub Release to a Discord channel as an embed.

Reads the release from the GitHub event payload (GITHUB_EVENT_PATH) and
sends one message to the webhook in DISCORD_RELEASE_WEBHOOK.

Everything shown comes from the release itself: name, tag, prerelease flag,
publication date, notes and assets. Nothing is invented.

MESSAGE chooses what is posted:
  announcement    (default) what is new and how to install, for #announcements
  release-notes   what is new and what was tested, for #release-notes
  known-issues    the known limitations, for #known-issues; nothing is posted
                  when the notes have no such section
  project-update  what changed and what still needs testing, for
                  #project-updates; stable releases only

Environment:
  GITHUB_EVENT_PATH         event JSON (a "release" object at top level)
  GITHUB_REPOSITORY         owner/name, used for links
  GITHUB_SERVER_URL         default https://github.com
  DISCORD_RELEASE_WEBHOOK   webhook URL (secret; never printed)
  WEBHOOK_SECRET_NAME       the secret's name, for messages in the log
  WEBHOOK_OPTIONAL=1        without a webhook: say so and stop, no error
  GITHUB_OUTPUT             gets "posted=true" once Discord took the message
  DISCORD_INVITE_URL        optional community invite shown in the embed
  DRY_RUN=1                 print the payload instead of sending
  TEST_LABEL=1              mark the message as an integration test
Only the Python standard library is used.
"""

import calendar
import json
import os
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

PROJECT = "CTR port"
NOTES_LIMIT = 1500          # characters of release notes in the embed
CHANNEL_LIMIT = 3900        # the same for the two other channels (Discord: 4096)
HTTP_TIMEOUT = 20           # seconds per request
MAX_429_RETRIES = 3         # only rate limits are retried: nothing was posted

COLOR_STABLE = 0x2ECC71     # green
COLOR_BETA = 0xF5A623       # CTR port orange
COLOR_PRE = 0x8E5CF7        # purple


def secret_name():
    return os.environ.get("WEBHOOK_SECRET_NAME") or "DISCORD_RELEASE_WEBHOOK"


def log(msg):
    print(msg, flush=True)


def fail(msg):
    print(f"::error::{msg}", flush=True)
    sys.exit(1)


BETA_RE = re.compile(r"(^|[^a-z])beta([^a-z]|$)")


def release_type(rel):
    """Beta if the tag says beta (or a pre-release's name does), Pre-release
    for other pre-releases, otherwise Stable. A stable release whose title only
    mentions the word beta stays Stable."""
    tag = (rel.get("tag_name") or "").lower()
    name = (rel.get("name") or "").lower()
    if BETA_RE.search(tag) or (rel.get("prerelease") and BETA_RE.search(name)):
        return "Beta", "🧪", COLOR_BETA
    if rel.get("prerelease"):
        return "Pre-release", "🔬", COLOR_PRE
    return "Stable", "✅", COLOR_STABLE


def pick_apk(assets):
    """Return the best APK asset, or None.

    Only fully uploaded assets count. Prefers a release build over
    debug/unsigned/test builds (as whole words, so "latest" is not "test"),
    then the largest."""
    apks = [a for a in assets
            if a.get("state", "uploaded") == "uploaded"
            and a.get("browser_download_url")
            and (a.get("name", "").lower().endswith(".apk")
                 or a.get("content_type") == "application/vnd.android.package-archive")]
    if not apks:
        return None, 0

    def rank(a):
        words = set(re.split(r"[^a-z0-9]+", a["name"].lower()))
        penalty = len(words & {"debug", "unsigned", "test"})
        return (penalty, -int(a.get("size") or 0))

    apks.sort(key=rank)
    return apks[0], len(apks)


def pick_source(assets, server, repo, tag):
    for a in assets:
        n = a.get("name", "").lower()
        if "source" in n and re.search(r"\.(tar\.(xz|gz|bz2|zst)|tgz|zip)$", n):
            return a["browser_download_url"], a["name"]
    quoted = urllib.parse.quote(tag, safe="")
    return f"{server}/{repo}/archive/refs/tags/{quoted}.zip", "Source code (zip)"


HEADING_RE = re.compile(r"^ {0,3}(#{1,6})\s+(.*?)\s*#*\s*$")
# The sections worth reading in a chat message; the rest is on the release page.
SECTIONS = ("what's new", "install")


def english_part(body):
    """The notes up to the first top-level heading with Arabic letters:
    announcements are in English only. Notes with nothing before it stay whole."""
    lines = (body or "").replace("\r\n", "\n").split("\n")
    for i, line in enumerate(lines):
        m = HEADING_RE.match(line)
        if m and len(m.group(1)) <= 2 and re.search(r"[\u0621-\u064a]", m.group(2)):
            return "\n".join(lines[:i]) if "".join(lines[:i]).strip() else "\n".join(lines)
    return "\n".join(lines)


def main_sections(text, sections=SECTIONS, headings=True):
    """Only these sections, or "" if the text has none of them."""
    kept, keep = [], False
    for line in text.split("\n"):
        m = HEADING_RE.match(line)
        if m:
            title = m.group(2).replace("\u2019", "'")
            keep = title.strip().lower() in sections
            if keep and not headings:
                continue
        if keep:
            kept.append(line)
    return "\n".join(kept)


def summarize_notes(body, url, limit=NOTES_LIMIT):
    """Make the release notes fit an embed without inventing anything."""
    text = (body or "").replace("\r\n", "\n")
    text = re.sub(r"<!--.*?-->", "", text, flags=re.S)
    lines = []
    for line in text.split("\n"):
        # Headings become bold lines: they read the same on every client.
        m = re.match(r"^\s{0,3}#{1,6}\s+(.*?)\s*#*\s*$", line)
        if m:
            line = f"**{m.group(1)}**"
        # Images do not render inside embed text.
        line = re.sub(r"!\[[^\]]*\]\([^)]*\)", "", line)
        lines.append(line.rstrip())
    text = re.sub(r"\n{3,}", "\n\n", "\n".join(lines)).strip()
    # Never let release notes ping anyone.
    text = text.replace("@everyone", "@\u200beveryone").replace("@here", "@\u200bhere")
    if not text:
        return "_No release notes were provided. See the release page for details._"
    if len(text) <= limit:
        return text
    cut = text[:limit]
    nl = cut.rfind("\n")
    if nl > limit // 2:
        cut = cut[:nl]
    return cut.rstrip() + f"\n\n…[Read the full release notes]({url})"


def human_size(n):
    n = float(n or 0)
    for unit in ("B", "KB", "MB", "GB"):
        if n < 1024 or unit == "GB":
            return f"{n:.0f} {unit}" if unit == "B" else f"{n:.1f} {unit}"
        n /= 1024


def build_payload(rel, repo, server, invite, test_label):
    tag = rel.get("tag_name") or ""
    name = (rel.get("name") or "").strip() or tag
    url = rel.get("html_url") or f"{server}/{repo}/releases/tag/{tag}"
    published = rel.get("published_at") or rel.get("created_at")
    rtype, remoji, color = release_type(rel)
    assets = rel.get("assets") or []
    apk, apk_count = pick_apk(assets)
    src_url, src_name = pick_source(assets, server, repo, tag)

    title = f"🚀 {PROJECT} {tag} released!"
    if test_label:
        title = "[TEST] " + title

    date_value = "Unknown"
    if published:
        try:
            ts = calendar.timegm(time.strptime(published, "%Y-%m-%dT%H:%M:%SZ"))
            date_value = f"<t:{ts}:D>"
        except ValueError:
            date_value = published

    if apk:
        dl = f"[{apk['name']}]({apk['browser_download_url']}) · {human_size(apk.get('size'))}"
        if apk_count > 1:
            dl += f"\n{apk_count - 1} more APK file(s) on the release page."
    else:
        dl = f"No APK is attached to this release yet. Check the [release page]({url})."

    fields = [
        {"name": "📦 Version", "value": f"`{tag}`", "inline": True},
        {"name": f"{remoji} Release type", "value": rtype, "inline": True},
        {"name": "📅 Published", "value": date_value, "inline": True},
        {"name": "📥 Download APK", "value": dl, "inline": False},
        {"name": "🔗 Links", "value":
            f"[Full release notes]({url}) · [{src_name}]({src_url}) · "
            f"[Report a bug]({server}/{repo}/issues)", "inline": False},
    ]
    if invite:
        fields.append({"name": "💬 Community", "value": invite, "inline": False})

    notes = english_part(rel.get("body"))
    description = f"**{name}**\nA new version of {PROJECT} is now available!\n\n" \
                  f"{summarize_notes(main_sections(notes) or notes, url)}"

    embed = {
        "title": title[:256],
        "url": url,
        "color": color,
        "description": description[:4096],
        "fields": fields,
        "footer": {"text": "CTR port is an unofficial project, not affiliated with "
                           "Activision, Beenox or Sony. You need your own legal copy: "
                           "game files are never provided."},
    }
    if published:
        embed["timestamp"] = published

    # Discord rejects embeds over 6000 characters in total: shorten the notes.
    def total(e):
        return (len(e["title"]) + len(e["description"]) + len(e["footer"]["text"])
                + sum(len(f["name"]) + len(f["value"]) for f in e["fields"]))
    over = total(embed) - 5900
    if over > 0:
        embed["description"] = embed["description"][:max(200, len(embed["description"]) - over - 60)] \
            + f"…\n[Read the full release notes]({url})"

    content = f"🚀 **{PROJECT} {tag}** is out ({rtype})."
    if test_label:
        content = ("🧪 **Integration test — not a new release.** This checks the "
                   "automatic release announcements using the existing release data.")

    buttons = []
    if apk:
        buttons.append({"type": 2, "style": 5, "label": "Download APK",
                        "url": apk["browser_download_url"]})
    buttons.append({"type": 2, "style": 5, "label": "Release notes", "url": url})

    return {
        "username": "CTR port Release Bot",
        "content": content,
        "embeds": [embed],
        "components": [{"type": 1, "components": buttons}],
        "allowed_mentions": {"parse": []},
    }


def build_channel_payload(kind, rel, repo, server, test_label):
    """The message for #release-notes or #known-issues, or None if the release
    notes say nothing on it. Taken from the notes as they are."""
    tag = rel.get("tag_name") or ""
    url = rel.get("html_url") or f"{server}/{repo}/releases/tag/{tag}"
    notes = english_part(rel.get("body"))
    if kind == "known-issues":
        title, color, button = f"⚠️ Known issues in {tag}", COLOR_BETA, \
            {"type": 2, "style": 5, "label": "Report a bug", "url": f"{server}/{repo}/issues/new/choose"}
        text = main_sections(notes, ("known limitations", "known issues"), headings=False)
        if not text.strip():
            return None
    else:
        title, color, button = f"📝 {PROJECT} {tag}: release notes", release_type(rel)[2], \
            {"type": 2, "style": 5, "label": "Full release notes", "url": url}
        text = main_sections(notes, ("what's new", "testing status")) or notes
    if test_label:
        title = "[TEST] " + title
    embed = {
        "title": title[:256],
        "url": url,
        "color": color,
        "description": summarize_notes(text, url, CHANNEL_LIMIT),
    }
    if rel.get("published_at"):
        embed["timestamp"] = rel["published_at"]
    return {
        "username": "CTR port Release Bot",
        "embeds": [embed],
        "components": [{"type": 1, "components": [button]}],
        "allowed_mentions": {"parse": []},
    }


def bullets(text):
    """The list items of a section, each on one line."""
    return [re.sub(r"\s+", " ", b).strip() for b in re.findall(r"^[-*] +(.+(?:\n +\S.*)*)", text, flags=re.M)]


def build_update_payload(rel, repo, server, test_label):
    """The message for #project-updates, or None for a beta or for notes
    without a list of what is new. Every line comes from the release notes."""
    if release_type(rel)[0] != "Stable":
        return None
    tag = rel.get("tag_name") or ""
    url = rel.get("html_url") or f"{server}/{repo}/releases/tag/{tag}"
    notes = english_part(rel.get("body"))
    new = bullets(main_sections(notes, ("what's new",), headings=False))
    if not new:
        return None
    text = "**What changed**\n" + "\n".join(f"- {b}" for b in new)
    untested = [re.sub(r"^\*\*Not tested:?\*\*:?\s*", "", b)
                for b in bullets(main_sections(notes, ("testing status",), headings=False)) if b.startswith("**Not tested")]
    if untested:
        text += "\n\n**Not tested yet, your results help**\n" + "\n".join(f"- {b[:1].upper()}{b[1:]}" for b in untested)
    embed = {
        "title": (("[TEST] " if test_label else "") + f"📌 Project update: {PROJECT} {tag}")[:256],
        "url": url,
        "color": COLOR_STABLE,
        "description": summarize_notes(text, url),
    }
    if rel.get("published_at"):
        embed["timestamp"] = rel["published_at"]
    return {
        "username": "CTR port Release Bot",
        "embeds": [embed],
        "components": [{"type": 1, "components": [
            {"type": 2, "style": 5, "label": "Release page", "url": url},
            {"type": 2, "style": 5, "label": "Report your device", "url": f"{server}/{repo}/issues/new/choose"}]}],
        "allowed_mentions": {"parse": []},
    }


def post(webhook, payload, with_components):
    query = {"wait": "true"}
    if with_components:
        query["with_components"] = "true"
    sep = "&" if "?" in webhook else "?"
    url = webhook + sep + urllib.parse.urlencode(query)
    body = dict(payload)
    if not with_components:
        body.pop("components", None)
    data = json.dumps(body).encode("utf-8")
    req = urllib.request.Request(url, data=data, method="POST", headers={
        "Content-Type": "application/json",
        "User-Agent": "ctr-port-release-announcer (GitHub Actions)",
    })
    with urllib.request.urlopen(req, timeout=HTTP_TIMEOUT) as resp:
        return resp.status, resp.read().decode("utf-8", "replace")


def send(webhook, payload):
    """Send once. Retry only when Discord says nothing was posted."""
    with_components = True
    attempt = 0
    while True:
        attempt += 1
        try:
            status, text = post(webhook, payload, with_components)
            msg = json.loads(text) if text else {}
            log(f"Discord accepted the message (HTTP {status}, message id {msg.get('id', '?')}).")
            return
        except urllib.error.HTTPError as e:
            detail = e.read().decode("utf-8", "replace")[:500]
            if e.code == 429 and attempt <= MAX_429_RETRIES:
                try:
                    wait = float(json.loads(detail).get("retry_after", 2))
                except ValueError:
                    wait = 2.0
                log(f"Rate limited by Discord; retrying in {wait:.1f}s.")
                time.sleep(min(wait, 30))
                continue
            if e.code == 400 and with_components:
                # Rejected before posting: send again without the buttons.
                log(f"Discord rejected the buttons (HTTP 400: {detail}); sending without them.")
                with_components = False
                continue
            if e.code in (401, 404):
                fail(f"Discord returned HTTP {e.code}: the webhook in {secret_name()} "
                     "is invalid or was deleted. Create a new one and update the secret.")
            fail(f"Discord returned HTTP {e.code}: {detail}")
        except urllib.error.URLError as e:
            # The request may or may not have reached Discord: do not resend.
            fail(f"Could not reach Discord ({e.reason}). Not retrying, to avoid a duplicate "
                 "announcement. Check the channel before re-running this job.")
        except TimeoutError:
            fail("Discord did not answer in time. Not retrying, to avoid a duplicate "
                 "announcement. Check the channel before re-running this job.")


def main():
    event_path = os.environ.get("GITHUB_EVENT_PATH")
    if not event_path or not os.path.exists(event_path):
        fail("GITHUB_EVENT_PATH is missing.")
    with open(event_path, encoding="utf-8") as f:
        event = json.load(f)
    rel = event.get("release")
    if not rel:
        fail("The event has no release object.")
    if rel.get("draft"):
        log("Release is a draft; nothing to announce.")
        return

    repo = os.environ.get("GITHUB_REPOSITORY") or (event.get("repository") or {}).get("full_name", "")
    server = os.environ.get("GITHUB_SERVER_URL", "https://github.com").rstrip("/")
    invite = os.environ.get("DISCORD_INVITE_URL", "").strip()
    test_label = os.environ.get("TEST_LABEL") == "1"
    kind = os.environ.get("MESSAGE") or "announcement"
    if kind not in ("announcement", "release-notes", "known-issues", "project-update"):
        fail(f"Unknown MESSAGE: {kind}")
    if kind == "announcement":
        payload = build_payload(rel, repo, server, invite, test_label)
    elif kind == "project-update":
        payload = build_update_payload(rel, repo, server, test_label)
    else:
        payload = build_channel_payload(kind, rel, repo, server, test_label)
    if payload is None:
        log(f"{kind}: this release has nothing for this channel; nothing to post.")
        return

    apk = next((b["url"] for b in payload["components"][0]["components"]
                if b["label"] == "Download APK"), None)
    log(f"Release: {rel.get('tag_name')} | type: {release_type(rel)[0]} | "
        f"message: {kind}" + (f" | APK: {apk or 'none attached'}" if kind == "announcement" else ""))

    if os.environ.get("DRY_RUN") == "1":
        log("DRY_RUN=1, not sending. Payload:")
        print(json.dumps(payload, indent=2, ensure_ascii=False))
        return

    webhook = os.environ.get("DISCORD_RELEASE_WEBHOOK", "").strip()
    if not webhook and os.environ.get("WEBHOOK_OPTIONAL") == "1":
        print(f"::notice::The {secret_name()} secret is not set: nothing was posted to this channel.", flush=True)
        return
    if not webhook:
        fail(f"The {secret_name()} secret is not set. Add it under "
             "Settings > Secrets and variables > Actions.")
    if not re.match(r"^https://(discord\.com|discordapp\.com|ptb\.discord\.com|canary\.discord\.com)/api/webhooks/", webhook):
        fail(f"{secret_name()} does not look like a Discord webhook URL.")
    send(webhook, payload)
    if os.environ.get("GITHUB_OUTPUT"):
        with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as out:
            out.write("posted=true\n")


if __name__ == "__main__":
    main()

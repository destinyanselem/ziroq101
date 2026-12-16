"""YouTube URL validation + yt-dlp option helper (cookies from a secret, never logged)."""
import os
import re
import tempfile
from urllib.parse import parse_qs, urlparse

# Keep this selector aligned with the tested notebook fallback: prefer separate
# video/audio streams up to 1080p, then fall back to a combined progressive stream.
YOUTUBE_FORMAT_SELECTOR = "bestvideo[height<=1080]+bestaudio/best[height<=1080]/best"

HOME_RUNNER_FIX = ("Free fix, no cookies needed: put the video in Google Drive, share it as 'Anyone with the link', "
                   "and paste that Drive link on the website instead (SETUP GUIDE, 'When YouTube blocks the worker').")

PLAIN_ERRORS = {
    "sign in to confirm": "YouTube blocked the download from GitHub's cloud server (it asked the server to prove it is not a bot). "
                          + HOME_RUNNER_FIX,
    "not a bot": "YouTube blocked the download from GitHub's cloud server. " + HOME_RUNNER_FIX,
    "private video": "This video is private, so it cannot be downloaded.",
    "members-only": "This video is for channel members only. ZIROQ does not bypass access controls.",
    "video unavailable": "This video is unavailable (removed, region-blocked or private).",
    "live event": "Live streams are not supported. Try again after the stream has ended.",
    "http error 429": "YouTube is rate-limiting this server right now. Try again in an hour.",
    "unable to download webpage": "The video link could not be opened. If it is a Google Drive link, set sharing to 'Anyone with the link'.",
    "unsupported url": "That link does not lead to a video file. For Google Drive, use the file's Share > Copy link (sharing: 'Anyone with the link').",
    "http error 403": "The video link refused the download. For Google Drive, set sharing to 'Anyone with the link' and try again.",
    "http error 404": "The video link was not found. Check that the link is complete and the file still exists.",
    "requested format is not available": "YouTube returned no downloadable formats for this video. The worker could not obtain a compatible stream; try again later or use an authorized local video file.",
    "no video formats found": "YouTube returned no video formats, usually because it blocks GitHub's cloud servers. " + HOME_RUNNER_FIX,
}


def validate_youtube_url(url):
    """Returns (video_id, canonical_url). Rejects local paths, playlists, channels and non-YouTube links."""
    text = str(url or "").strip().strip("\"'")
    if not text or len(text) > 300 or any(c in text for c in "\n\r\t "):
        raise ValueError("Enter one YouTube video link.")
    if re.match(r"^(file:|/|\.|~|[A-Za-z]:\\)", text) or "\\" in text:
        raise ValueError("Only YouTube links are accepted (not file paths).")
    if not re.match(r"^https?://", text):
        text = "https://" + text
    parsed = urlparse(text)
    if parsed.scheme not in ("http", "https"):
        raise ValueError("Only http/https YouTube links are accepted.")
    host = (parsed.hostname or "").lower()
    for prefix in ("www.", "m."):
        if host.startswith(prefix):
            host = host[len(prefix):]
    video_id = ""
    if host == "youtu.be":
        video_id = parsed.path.strip("/").split("/")[0]
    elif host in ("youtube.com", "music.youtube.com"):
        if parsed.path == "/watch":
            video_id = parse_qs(parsed.query).get("v", [""])[0]
        elif parsed.path.startswith(("/shorts/", "/embed/", "/live/")):
            parts = parsed.path.split("/")
            video_id = parts[2] if len(parts) > 2 else ""
        elif parsed.path.startswith("/playlist"):
            raise ValueError("Playlists are not supported. Paste one video link.")
    else:
        raise ValueError("Only youtube.com and youtu.be links are accepted.")
    if not re.fullmatch(r"[A-Za-z0-9_-]{11}", video_id or ""):
        raise ValueError("That does not look like a single YouTube video link.")
    return video_id, f"https://www.youtube.com/watch?v={video_id}"


_PRIVATE_HOST = re.compile(r"^(localhost|.*\.local|.*\.internal|0\.0\.0\.0|127\.\d+\.\d+\.\d+|10\.\d+\.\d+\.\d+|"
                           r"192\.168\.\d+\.\d+|169\.254\.\d+\.\d+|172\.(1[6-9]|2\d|3[01])\.\d+\.\d+|\[?::1\]?)$")


def classify_source_url(url):
    """Returns ("youtube", video_id, canonical_url) or ("link", "", https_url) for a Google Drive / direct video link.

    Any non-YouTube https link (Google Drive share link, Dropbox, a direct .mp4 URL, ...) is downloaded by yt-dlp
    and then handed to the engine as a local file, so YouTube's cloud-server bot check is never involved."""
    text = str(url or "").strip().strip("\"'")
    if not text or len(text) > 300 or any(c in text for c in "\n\r\t "):
        raise ValueError("Enter one video link.")
    if re.match(r"^(file:|/|\.|~|[A-Za-z]:\\)", text) or "\\" in text:
        raise ValueError("Only web links are accepted (not file paths).")
    if not re.match(r"^https?://", text):
        text = "https://" + text
    parsed = urlparse(text)
    host = (parsed.hostname or "").lower()
    bare = host[4:] if host.startswith("www.") else host[2:] if host.startswith("m.") else host
    if bare in ("youtu.be", "youtube.com", "music.youtube.com"):
        video_id, canonical = validate_youtube_url(text)
        return "youtube", video_id, canonical
    if parsed.scheme != "https":
        raise ValueError("Only https links are accepted.")
    if not host or "." not in host or _PRIVATE_HOST.match(host):
        raise ValueError("That link does not point to a public website.")
    return "link", "", text


def link_download_opts(out_dir):
    """yt-dlp options for a Google Drive / direct video link (no YouTube client tricks needed)."""
    return {
        "quiet": False, "no_warnings": False, "noplaylist": True,
        "outtmpl": os.path.join(out_dir, "%(title).70B.%(ext)s"),
        "restrictfilenames": True,
        "format": "bestvideo[height<=1080]+bestaudio/best[height<=1080]/best",
        "merge_output_format": "mp4",
        "retries": 5, "socket_timeout": 30,
    }


def plain_download_error(message):
    low = str(message).lower()
    for needle, text in PLAIN_ERRORS.items():
        if needle in low:
            return text
    return "The download failed: " + str(message)[:240]


def write_cookie_file(cookies_text, directory=None):
    """Writes the secret cookies to a private temp file (mode 600). Returns the path or None. Content is never logged."""
    text = (cookies_text or "").strip()
    if not text:
        return None
    if "\t" not in text and "# Netscape" not in text:
        raise ValueError("The cookies secret is not in cookies.txt (Netscape) format.")
    fd, path = tempfile.mkstemp(prefix="yt_cookies_", suffix=".txt", dir=directory)
    with os.fdopen(fd, "w", encoding="utf-8") as f:
        f.write(text + "\n")
    os.chmod(path, 0o600)
    return path


def cookie_file_summary(path):
    """Return non-sensitive diagnostics about a Netscape cookie file; never expose cookie values."""
    if not path or not os.path.isfile(path):
        return {"valid_rows": 0, "youtube_google_rows": 0, "has_session_cookie": False}
    valid_rows = 0
    youtube_google_rows = 0
    has_session_cookie = False
    session_names = {
        "SID", "HSID", "SSID", "APISID", "SAPISID", "LOGIN_INFO",
        "__Secure-1PSID", "__Secure-3PSID", "__Secure-1PAPISID", "__Secure-3PAPISID",
    }
    try:
        with open(path, "r", encoding="utf-8", errors="replace") as handle:
            for raw in handle:
                line = raw.rstrip("\r\n")
                if not line or line.startswith("#") and not line.startswith("#HttpOnly_"):
                    continue
                if line.startswith("#HttpOnly_"):
                    line = line[len("#HttpOnly_"):]
                fields = line.split("\t")
                if len(fields) != 7:
                    continue
                valid_rows += 1
                domain = fields[0].lower().lstrip(".")
                name = fields[5]
                if domain == "youtube.com" or domain.endswith(".youtube.com") or domain == "google.com" or domain.endswith(".google.com"):
                    youtube_google_rows += 1
                    if name in session_names:
                        has_session_cookie = True
    except OSError:
        return {"valid_rows": 0, "youtube_google_rows": 0, "has_session_cookie": False}
    return {
        "valid_rows": valid_rows,
        "youtube_google_rows": youtube_google_rows,
        "has_session_cookie": has_session_cookie,
    }


def ydl_extra_opts(env=None):
    """Extra yt-dlp options for the worker: cookies if present, and a JS runtime hint when deno is installed."""
    env = os.environ if env is None else env
    opts = {}
    cookie_path = env.get("ZIROQ_COOKIE_FILE", "")
    if cookie_path and os.path.isfile(cookie_path):
        opts["cookiefile"] = cookie_path
    import shutil
    if shutil.which("deno"):
        opts["js_runtimes"] = {"deno": {}}
    # Keep yt-dlp's maintained default client set, then add mweb as a PO-token-backed
    # fallback. Hard-pinning tv/web_safari can produce zero formats as YouTube changes.
    opts["extractor_args"] = {
        "youtube": {"player_client": ["default", "mweb"]},
        "youtubepot-bgutilhttp": {"base_url": "http://127.0.0.1:4416"},
    }
    opts["socket_timeout"] = 30
    return opts

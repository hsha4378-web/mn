"""Minimal dependency-free ONVIF client: WS-Discovery, device info, profiles,
best (highest resolution) stream URI, snapshot URI and PTZ control."""
from __future__ import annotations

import base64
import hashlib
import ipaddress
import os
import socket
import time
import uuid
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta, timezone
from urllib.parse import urlsplit, urlunsplit
from xml.sax.saxutils import escape

import requests
from requests.auth import HTTPDigestAuth

SCHEMA = "http://www.onvif.org/ver10/schema"
DEVICE = "http://www.onvif.org/ver10/device/wsdl"
MEDIA = "http://www.onvif.org/ver10/media/wsdl"
PTZ = "http://www.onvif.org/ver20/ptz/wsdl"
WSSE = "http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-wssecurity-secext-1.0.xsd"
WSU = "http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-wssecurity-utility-1.0.xsd"
PW_DIGEST = "http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-username-token-profile-1.0#PasswordDigest"
B64 = "http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-soap-message-security-1.0#Base64Binary"


class OnvifError(Exception):
    pass


def _local(tag: str) -> str:
    return tag.rsplit("}", 1)[-1]


def _find(el, name):
    for e in el.iter():
        if _local(e.tag) == name:
            return e
    return None


def _findall(el, name):
    return [e for e in el.iter() if _local(e.tag) == name]


def _text(el, name, default=""):
    e = _find(el, name) if el is not None else None
    return (e.text or "").strip() if e is not None and e.text else default


class OnvifClient:
    def __init__(self, host: str, port: int = 80, user: str = "", password: str = "", xaddr: str = "",
                 timeout: float = 8.0):
        self.host = host
        self.user = user
        self.password = password
        self.timeout = timeout
        self.device_url = xaddr or f"http://{host}:{port or 80}/onvif/device_service"
        self.media_url = ""
        self.ptz_url = ""
        self._offset = timedelta(0)
        self._http_digest = False

    # --------------------------------------------------------------- transport
    def _header(self) -> str:
        if not self.user:
            return ""
        created = (datetime.now(timezone.utc) + self._offset).strftime("%Y-%m-%dT%H:%M:%S.000Z")
        nonce = os.urandom(16)
        digest = base64.b64encode(hashlib.sha1(nonce + created.encode() + self.password.encode()).digest()).decode()
        return (f'<s:Header><Security s:mustUnderstand="1" xmlns="{WSSE}"><UsernameToken>'
                f"<Username>{escape(self.user)}</Username>"
                f'<Password Type="{PW_DIGEST}">{digest}</Password>'
                f'<Nonce EncodingType="{B64}">{base64.b64encode(nonce).decode()}</Nonce>'
                f'<Created xmlns="{WSU}">{created}</Created>'
                f"</UsernameToken></Security></s:Header>")

    def _call(self, url: str, body: str, auth: bool = True) -> ET.Element:
        env = ('<?xml version="1.0" encoding="UTF-8"?>'
               '<s:Envelope xmlns:s="http://www.w3.org/2003/05/soap-envelope">'
               f'{self._header() if auth else ""}<s:Body>{body}</s:Body></s:Envelope>')
        headers = {"Content-Type": "application/soap+xml; charset=utf-8"}
        http_auth = HTTPDigestAuth(self.user, self.password) if (self._http_digest and auth) else None
        try:
            r = requests.post(url, data=env.encode("utf-8"), headers=headers, timeout=self.timeout, auth=http_auth)
            if r.status_code == 401 and auth and self.user and not self._http_digest:
                self._http_digest = True  # some devices want HTTP digest instead of WS-Security
                r = requests.post(url, data=env.encode("utf-8"), headers=headers, timeout=self.timeout,
                                  auth=HTTPDigestAuth(self.user, self.password))
        except requests.RequestException as e:
            raise OnvifError(f"connection failed: {e.__class__.__name__}") from e
        try:
            root = ET.fromstring(r.content)
        except ET.ParseError as e:
            raise OnvifError(f"HTTP {r.status_code}: invalid response") from e
        fault = _find(root, "Fault")
        if fault is not None:
            reason = _text(fault, "Text") or _text(fault, "faultstring") or "SOAP fault"
            if r.status_code == 401 or "auth" in reason.lower() or "NotAuthorized" in ET.tostring(fault, "unicode"):
                raise OnvifError("authentication failed (wrong username/password)")
            raise OnvifError(reason)
        if r.status_code >= 400:
            raise OnvifError(f"HTTP {r.status_code}")
        return root

    def _fix_host(self, url: str) -> str:
        """Cameras behind NAT often report an internal address: keep the host the user typed."""
        if not url or not self.host:
            return url
        p = urlsplit(url)
        if p.hostname and p.hostname != self.host:
            netloc = self.host + (f":{p.port}" if p.port else "")
            return urlunsplit((p.scheme, netloc, p.path, p.query, p.fragment))
        return url

    # --------------------------------------------------------------- device
    def connect(self) -> dict:
        """Sync clock, read capabilities and device info. Returns device info."""
        try:
            root = self._call(self.device_url, f'<GetSystemDateAndTime xmlns="{DEVICE}"/>', auth=False)
            utc = _find(root, "UTCDateTime")
            if utc is not None:
                cam = datetime(int(_text(utc, "Year")), int(_text(utc, "Month")), int(_text(utc, "Day")),
                               int(_text(utc, "Hour")), int(_text(utc, "Minute")), int(_text(utc, "Second")),
                               tzinfo=timezone.utc)
                self._offset = cam - datetime.now(timezone.utc)
        except (OnvifError, ValueError):
            pass
        root = self._call(self.device_url, f'<GetCapabilities xmlns="{DEVICE}"><Category>All</Category></GetCapabilities>')
        for cap_name, attr in (("Media", "media_url"), ("PTZ", "ptz_url")):
            for el in _findall(root, cap_name):
                x = _text(el, "XAddr")
                if x:
                    setattr(self, attr, self._fix_host(x))
                    break
        if not self.media_url:
            self.media_url = self.device_url
        info = self._call(self.device_url, f'<GetDeviceInformation xmlns="{DEVICE}"/>')
        return {k: _text(info, k) for k in ("Manufacturer", "Model", "FirmwareVersion", "SerialNumber")}

    def profiles(self) -> list[dict]:
        root = self._call(self.media_url, f'<GetProfiles xmlns="{MEDIA}"/>')
        out = []
        for p in _findall(root, "Profiles"):
            vec = _find(p, "VideoEncoderConfiguration")
            res = _find(vec, "Resolution") if vec is not None else None
            rc = _find(vec, "RateControl") if vec is not None else None
            try:
                w, h = int(_text(res, "Width", "0")), int(_text(res, "Height", "0"))
            except ValueError:
                w = h = 0
            out.append({
                "token": p.get("token", ""),
                "name": _text(p, "Name"),
                "encoding": _text(vec, "Encoding") if vec is not None else "",
                "width": w,
                "height": h,
                "fps": float(_text(rc, "FrameRateLimit", "0") or 0) if rc is not None else 0.0,
                "bitrate": int(float(_text(rc, "BitrateLimit", "0") or 0)) if rc is not None else 0,
                "ptz": _find(p, "PTZConfiguration") is not None,
            })
        return out

    def stream_uri(self, token: str) -> str:
        body = (f'<GetStreamUri xmlns="{MEDIA}"><StreamSetup>'
                f'<Stream xmlns="{SCHEMA}">RTP-Unicast</Stream>'
                f'<Transport xmlns="{SCHEMA}"><Protocol>RTSP</Protocol></Transport>'
                f"</StreamSetup><ProfileToken>{escape(token)}</ProfileToken></GetStreamUri>")
        return self._fix_host(_text(self._call(self.media_url, body), "Uri"))

    def snapshot_uri(self, token: str) -> str:
        body = f'<GetSnapshotUri xmlns="{MEDIA}"><ProfileToken>{escape(token)}</ProfileToken></GetSnapshotUri>'
        return self._fix_host(_text(self._call(self.media_url, body), "Uri"))

    def best_stream(self) -> dict:
        """Profile with the highest resolution (then fps, then bitrate) plus its RTSP URI."""
        profiles = [p for p in self.profiles() if p["token"]]
        if not profiles:
            raise OnvifError("camera has no media profiles")
        profiles.sort(key=lambda p: (p["width"] * p["height"], p["fps"], p["bitrate"]), reverse=True)
        best = dict(profiles[0])
        best["uri"] = self.stream_uri(best["token"])
        ptz = next((p for p in profiles if p["ptz"]), None)
        best["ptz_token"] = ptz["token"] if (ptz and self.ptz_url) else ""
        best["all"] = profiles
        return best

    # --------------------------------------------------------------- PTZ
    def continuous_move(self, token: str, x: float = 0.0, y: float = 0.0, zoom: float = 0.0) -> None:
        url = self.ptz_url or self.device_url
        vel = ""
        if x or y:
            vel += f'<PanTilt xmlns="{SCHEMA}" x="{x:.2f}" y="{y:.2f}"/>'
        if zoom:
            vel += f'<Zoom xmlns="{SCHEMA}" x="{zoom:.2f}"/>'
        self._call(url, f'<ContinuousMove xmlns="{PTZ}"><ProfileToken>{escape(token)}</ProfileToken>'
                        f"<Velocity>{vel}</Velocity></ContinuousMove>")

    def stop(self, token: str) -> None:
        self._call(self.ptz_url or self.device_url,
                   f'<Stop xmlns="{PTZ}"><ProfileToken>{escape(token)}</ProfileToken>'
                   "<PanTilt>true</PanTilt><Zoom>true</Zoom></Stop>")

    def goto_home(self, token: str) -> None:
        self._call(self.ptz_url or self.device_url,
                   f'<GotoHomePosition xmlns="{PTZ}"><ProfileToken>{escape(token)}</ProfileToken></GotoHomePosition>')


# ------------------------------------------------------------------- WS-Discovery
def _local_ipv4() -> list[str]:
    ips = set()
    try:
        for info in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET):
            ips.add(info[4][0])
    except OSError:
        pass
    try:  # address of the default route
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("10.255.255.255", 1))
        ips.add(s.getsockname()[0])
        s.close()
    except OSError:
        pass
    return [ip for ip in ips if not ip.startswith("127.")]


def discover(timeout: float = 3.0) -> list[dict]:
    """Find ONVIF cameras on the local network (WS-Discovery multicast probe)."""
    probes = []
    for types in ('<d:Types xmlns:dn="http://www.onvif.org/ver10/network/wsdl">dn:NetworkVideoTransmitter</d:Types>', ""):
        probes.append((
            '<?xml version="1.0" encoding="UTF-8"?>'
            '<e:Envelope xmlns:e="http://www.w3.org/2003/05/soap-envelope" '
            'xmlns:w="http://schemas.xmlsoap.org/ws/2004/08/addressing" '
            'xmlns:d="http://schemas.xmlsoap.org/ws/2005/04/discovery">'
            f"<e:Header><w:MessageID>uuid:{uuid.uuid4()}</w:MessageID>"
            "<w:To e:mustUnderstand=\"true\">urn:schemas-xmlsoap-org:ws:2005:04:discovery</w:To>"
            '<w:Action e:mustUnderstand="true">http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</w:Action>'
            f"</e:Header><e:Body><d:Probe>{types}</d:Probe></e:Body></e:Envelope>").encode())

    socks = []
    for ip in _local_ipv4() or ["0.0.0.0"]:
        try:
            s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM, socket.IPPROTO_UDP)
            s.setsockopt(socket.IPPROTO_IP, socket.IP_MULTICAST_TTL, 2)
            if ip != "0.0.0.0":
                s.setsockopt(socket.IPPROTO_IP, socket.IP_MULTICAST_IF, socket.inet_aton(ip))
            s.bind((ip, 0))
            s.setblocking(False)
            socks.append(s)
        except OSError:
            continue

    found: dict[str, dict] = {}
    end = time.monotonic() + timeout
    for s in socks:
        for msg in probes:
            try:
                s.sendto(msg, ("239.255.255.250", 3702))
            except OSError:
                pass
    while time.monotonic() < end:
        got = False
        for s in socks:
            try:
                data, addr = s.recvfrom(65535)
            except (BlockingIOError, OSError):
                continue
            got = True
            try:
                root = ET.fromstring(data)
            except ET.ParseError:
                continue
            xaddrs = _text(root, "XAddrs").split()
            if not xaddrs:
                continue
            ip = addr[0]
            xaddr = next((x for x in xaddrs if urlsplit(x).hostname == ip), xaddrs[0])
            scopes = _text(root, "Scopes").split()
            name = hw = ""
            for sc in scopes:
                if "/name/" in sc:
                    name = requests.utils.unquote(sc.rsplit("/name/", 1)[1])
                elif "/hardware/" in sc:
                    hw = requests.utils.unquote(sc.rsplit("/hardware/", 1)[1])
            p = urlsplit(xaddr)
            found[ip] = {"ip": ip, "port": p.port or 80, "xaddr": xaddr, "name": name, "hardware": hw}
        if not got:
            time.sleep(0.05)
    for s in socks:
        s.close()
    return sorted(found.values(), key=lambda d: ipaddress.ip_address(d["ip"]))

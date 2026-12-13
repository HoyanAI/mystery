#!/usr/bin/env python3
"""Minimal SparkOne API client for QA scripts; standard library only.

Accounts come from a local JSON file named by SPARKONE_QA_ACCOUNTS, kept outside
the repository and run directories:
    {"A-admin": {"username": "...", "password": "...", "tenant": "...", "tenant_code": "..."}}
"""
import json
import os
from pathlib import Path
import urllib.error
import urllib.parse
import urllib.request
import uuid

BASE_URL = os.environ.get('SPARKONE_BASE_URL', 'http://127.0.0.1:8084')
CLIENT_ID = os.environ.get('SPARKONE_CLIENT_ID', 'e5cd7e4891bf95d1d19206ce24a7b32e')

class Response:
    def __init__(self, status, body, headers):
        self.status, self.body, self.headers = status, body, headers

    @property
    def json(self):
        try:
            return json.loads(self.body)
        except (TypeError, ValueError):
            return {}

    @property
    def code(self):
        return self.json.get('code')

    @property
    def msg(self):
        return self.json.get('msg')

    @property
    def data(self):
        return self.json.get('data')

    @property
    def rows(self):
        return self.json.get('rows') or []

    @property
    def total(self):
        return self.json.get('total')

    def summary(self):
        """Evidence-safe summary; never includes request credentials."""
        return {'status': self.status, 'code': self.code, 'msg': self.msg, 'total': self.total}

def biz_ok(response):
    if response.status != 200 or response.code != 200:
        raise AssertionError(f'expected business success, got {response.summary()}')
    return response

def biz_error(response, code=None):
    """Assert a rejection: HTTP 200 with a body code other than 200 also counts."""
    actual = response.code if response.code is not None else response.status
    if actual == 200 or response.status == 0 or (code is not None and actual != code):
        raise AssertionError(f'expected business error {code or ""}, got {response.summary()}')
    return response

def _multipart(fields, files):
    boundary = uuid.uuid4().hex
    out = b''
    for key, value in (fields or {}).items():
        out += f'--{boundary}\r\nContent-Disposition: form-data; name="{key}"\r\n\r\n{value}\r\n'.encode()
    for key, (name, ctype, content) in files.items():
        out += (f'--{boundary}\r\nContent-Disposition: form-data; name="{key}"; filename="{name}"\r\n'
                f'Content-Type: {ctype}\r\n\r\n').encode() + content + b'\r\n'
    return out + f'--{boundary}--\r\n'.encode(), 'multipart/form-data; boundary=' + boundary

class Api:
    def __init__(self, token=None, tenant_code=None, base_url=None, client_id=CLIENT_ID):
        self.token, self.tenant_code, self.client_id = token, tenant_code, client_id
        self.base_url = base_url or BASE_URL

    @classmethod
    def login(cls, username, password, tenant='000000', tenant_code=None, base_url=None, **extra):
        api = cls(tenant_code=tenant_code, base_url=base_url)
        body = {'clientId': api.client_id, 'grantType': 'password', 'tenantId': tenant,
                'username': username, 'password': password, **extra}
        token = (biz_ok(api.post('/auth/login', body)).data or {}).get('access_token')
        if not token:
            raise AssertionError('login returned no access_token')
        api.token = token
        return api

    @classmethod
    def login_as(cls, alias, base_url=None):
        path = os.environ.get('SPARKONE_QA_ACCOUNTS')
        if not path:
            raise RuntimeError('SPARKONE_QA_ACCOUNTS is not set')
        account = json.loads(Path(path).read_text(encoding='utf-8'))[alias]
        return cls.login(account['username'], account['password'], account.get('tenant', '000000'),
                         account.get('tenant_code'), base_url)

    def _open(self, method, path, params, body, headers, files):
        url = self.base_url + path
        if params:
            url += '?' + urllib.parse.urlencode(params, doseq=True)
        merged = {}
        if self.token:
            merged['Authorization'] = 'Bearer ' + self.token
        if self.client_id:
            merged['clientid'] = self.client_id
        if self.tenant_code:
            merged['X-Tenant-Code'] = self.tenant_code
        data = None
        if files is not None:
            data, merged['Content-Type'] = _multipart(body, files)
        elif body is not None:
            data, merged['Content-Type'] = json.dumps(body).encode(), 'application/json'
        merged.update(headers or {})
        return urllib.request.Request(url, data=data, headers=merged, method=method)

    def request(self, method, path, body=None, params=None, headers=None, files=None, timeout=30, raw=False):
        req = self._open(method, path, params, body, headers, files)
        try:
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                content = resp.read()
                return Response(resp.status, content if raw else content.decode('utf-8', 'replace'), dict(resp.headers))
        except urllib.error.HTTPError as exc:
            return Response(exc.code, exc.read().decode('utf-8', 'replace'), dict(exc.headers))
        except OSError as exc:
            return Response(0, str(exc), {})

    def get(self, path, **kw):
        return self.request('GET', path, **kw)

    def post(self, path, body=None, **kw):
        return self.request('POST', path, body, **kw)

    def put(self, path, body=None, **kw):
        return self.request('PUT', path, body, **kw)

    def delete(self, path, **kw):
        return self.request('DELETE', path, **kw)

    def stream_events(self, path, body=None, params=None, headers=None, timeout=180):
        """Yield raw SSE data payloads one at a time, so timing and frames stay observable."""
        accept = {'Accept': 'text/event-stream', **(headers or {})}
        req = self._open('POST' if body is not None else 'GET', path, params, body, accept, None)
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            for line in resp:
                text = line.decode('utf-8', 'replace').rstrip('\r\n')
                if text.startswith('data:'):
                    yield text[5:].strip()

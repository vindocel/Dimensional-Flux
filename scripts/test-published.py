"""Store lookup regression tests use mocked responses and never access accounts."""

from contextlib import nullcontext, redirect_stderr
import importlib.util
import io
import json
import os
from pathlib import Path
import runpy
import tempfile
import unittest
from unittest.mock import Mock, patch
from urllib.error import HTTPError, URLError
from urllib.request import Request

SPEC = importlib.util.spec_from_file_location("published", Path(__file__).with_name("check-published.py"))
published = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(published)
MC = "26.1.2"
VERSION = "0.2.8"
NAME = f"v{VERSION}+{MC}"
FILE = f"dimensional-flux-{VERSION}+{MC}.jar"
TOOLS_URL = "https://api.curse.tools/v1/cf/mods/123/files"
PAGE_SIZE = published.CURSE_TOOLS_PAGE_SIZE


def cf_page(files, project=123):
    return {"id": project, "files": files}


def cf_file(name=NAME, filename=FILE, mc=MC, loader="NeoForge"):
    return {"display": name, "name": filename, "versions": [mc, loader]}


def tools_file(file_id=1, name=NAME, filename=FILE, mc=MC, loader="NeoForge"):
    return {"id": file_id, "modId": 123, "displayName": name, "fileName": filename,
            "gameVersions": [mc, loader]}


def tools_page(files, index=0, total=None, **pagination):
    return {"data": files, "pagination": {"index": index, "pageSize": PAGE_SIZE,
            "resultCount": len(files), "totalCount": len(files) if total is None else total,
            **pagination}}


def unrelated_page(mc="26.3"):
    files = [tools_file(file_id, mc=mc) for file_id in range(1, PAGE_SIZE + 1)]
    return tools_page(files, total=PAGE_SIZE + 1)


def http_response(status, body):
    response = Mock()
    response.status = status
    response.read.return_value = body
    return nullcontext(response)


def mr_version(name=NAME, filename=FILE, mc=MC, loader="neoforge"):
    return {"version_number": name, "game_versions": [mc], "loaders": [loader],
            "files": [{"filename": filename}]}


class PublishedChecks(unittest.TestCase):
    def plan(self):
        return published.publication_plan("123", "project", "token", MC, VERSION,
                                          "dimensionalflux")

    @patch.object(published, "fetch_json")
    def test_both_missing(self, fetch):
        fetch.side_effect = [cf_page([]), []]
        self.assertEqual(self.plan(), {"curseforge": True, "modrinth": True})

    @patch.object(published, "fetch_json")
    def test_both_exist(self, fetch):
        fetch.side_effect = [cf_page([cf_file()]), [mr_version()]]
        self.assertEqual(self.plan(), {"curseforge": False, "modrinth": False})

    @patch.object(published, "fetch_json")
    def test_only_modrinth_missing(self, fetch):
        fetch.side_effect = [cf_page([cf_file()]), []]
        self.assertEqual(self.plan(), {"curseforge": False, "modrinth": True})

    @patch.object(published, "fetch_json")
    def test_only_curseforge_missing(self, fetch):
        fetch.side_effect = [cf_page([]), [mr_version()]]
        self.assertEqual(self.plan(), {"curseforge": True, "modrinth": False})

    @patch.object(published, "fetch_json")
    def test_legacy_display_name_uses_filename(self, fetch):
        fetch.side_effect = [cf_page([cf_file(name="Dimensional Flux 0.2.8")]),
                             [mr_version(name="older-title")]]
        self.assertEqual(self.plan(), {"curseforge": False, "modrinth": False})

    @patch.object(published, "fetch_json")
    def test_names_without_v(self, fetch):
        fetch.side_effect = [cf_page([cf_file(name=NAME[1:], filename="other.jar")]),
                             [mr_version(name=NAME[1:], filename="other.jar")]]
        self.assertEqual(self.plan(), {"curseforge": False, "modrinth": False})

    @patch.object(published, "fetch_json")
    def test_other_minecraft_or_loader_does_not_match(self, fetch):
        fetch.side_effect = [cf_page([cf_file(mc="26.3")]), [mr_version(loader="fabric")]]
        self.assertEqual(self.plan(), {"curseforge": True, "modrinth": True})

    @patch.object(published, "fetch_json")
    def test_other_channel_does_not_match(self, fetch):
        beta = f"v{VERSION}-beta.1+{MC}"
        fetch.side_effect = [cf_page([cf_file(name=beta, filename="beta.jar")]),
                             [mr_version(name=beta, filename="beta.jar")]]
        self.assertEqual(self.plan(), {"curseforge": True, "modrinth": True})

    @patch.object(published, "fetch_json")
    def test_cfwidget_public_endpoint_without_credentials(self, fetch):
        fetch.side_effect = [cf_page([cf_file()]), []]
        self.assertEqual(self.plan(), {"curseforge": False, "modrinth": True})
        self.assertEqual(fetch.call_args_list[0].args, ("https://api.cfwidget.com/123", {}))
        self.assertEqual(fetch.call_count, 2)
        self.assertTrue(fetch.call_args_list[1].args[0].startswith("https://api.modrinth.com/"))

    @patch.object(published, "fetch_json")
    def test_wrong_curseforge_loader_does_not_match(self, fetch):
        fetch.side_effect = [cf_page([cf_file(loader="Forge")]), []]
        self.assertEqual(self.plan(), {"curseforge": True, "modrinth": True})

    @patch.object(published, "fetch_json")
    def test_lookup_failure_does_not_produce_plan(self, fetch):
        fetch.side_effect = [cf_page([]), RuntimeError("Modrinth unavailable")]
        with self.assertRaisesRegex(RuntimeError, "Modrinth unavailable"):
            self.plan()

    @patch.object(published, "fetch_json")
    def test_invalid_cfwidget_response_uses_fallback(self, fetch):
        for response in (None, {}, {"id": 123}, cf_page([], project=456), cf_page([], project=123.0),
                         cf_page({}), cf_page([{}]), cf_page([cf_file(), {}]),
                         cf_page([{**cf_file(), "versions": MC}])):
            with self.subTest(response=response):
                fetch.side_effect = [response, tools_page([tools_file()]), []]
                self.assertEqual(self.plan(), {"curseforge": False, "modrinth": True})

    @patch.object(published, "build_opener")
    @patch.object(published, "urlopen")
    def test_cfwidget_transport_errors_use_fallback(self, urlopen, build_opener):
        build_opener.return_value.open.return_value = http_response(
            200, json.dumps(tools_page([])).encode())
        for response in (TimeoutError(), URLError("offline"), ConnectionResetError(),
                         HTTPError("https://api.cfwidget.com/123", 503, "offline", {}, None),
                         http_response(202, b'{"id": 123, "files": []}'),
                         http_response(200, b"{invalid json")):
            with self.subTest(response=response):
                build_opener.return_value.open.reset_mock()
                urlopen.side_effect = [response, http_response(200, b"[]")]
                self.assertEqual(self.plan(), {"curseforge": True, "modrinth": True})
                request = build_opener.return_value.open.call_args.args[0]
                self.assertEqual(request.header_items(), [("User-agent", "DimensionalFlux/release-check")])
                self.assertEqual(build_opener.return_value.open.call_args.kwargs, {"timeout": 30})

    @patch.object(published, "fetch_json")
    def test_fallback_finds_later_page_for_either_matrix_target(self, fetch):
        for minecraft in (MC, "26.3"):
            with self.subTest(minecraft=minecraft):
                fetch.reset_mock()
                # The 26.1.2 file matches by filename and the 26.3 file by name without v.
                matching = (tools_file(PAGE_SIZE + 1, name="older-title") if minecraft == MC else
                            tools_file(PAGE_SIZE + 1, name=f"{VERSION}+26.3", filename="other.jar", mc=minecraft))
                first = unrelated_page("26.3" if minecraft == MC else MC)
                fetch.side_effect = [RuntimeError("unavailable"), first,
                                     tools_page([matching], index=PAGE_SIZE, total=PAGE_SIZE + 1), []]
                self.assertEqual(published.publication_plan("123", "project", "token", minecraft, VERSION,
                                                          "dimensionalflux"),
                                 {"curseforge": False, "modrinth": True})
                self.assertEqual([call.args for call in fetch.call_args_list[1:3]], [
                    (f"{TOOLS_URL}?index=0&pageSize={PAGE_SIZE}", {}),
                    (f"{TOOLS_URL}?index={PAGE_SIZE}&pageSize={PAGE_SIZE}", {}),
                ])

    @patch.object(published, "fetch_json")
    def test_fallback_confirms_absence_after_all_pages(self, fetch):
        first = unrelated_page()
        first["data"][0] = tools_file(loader="Forge")
        beta = tools_file(PAGE_SIZE + 1, name=f"v{VERSION}-beta.1+{MC}", filename="beta.jar")
        fetch.side_effect = [None, first, tools_page([beta], index=PAGE_SIZE, total=PAGE_SIZE + 1), [mr_version()]]
        self.assertEqual(self.plan(), {"curseforge": True, "modrinth": False})
        self.assertEqual(fetch.call_count, 4)

    @patch.object(published, "fetch_json")
    def test_fallback_rejects_invalid_files_even_after_a_match(self, fetch):
        for invalid in ({}, {"id": 0}, {"id": True}, {"id": "2"}, {"modId": 456},
                        {"modId": 123.0}, {"displayName": None}, {"fileName": ""},
                        {"gameVersions": []}, {"gameVersions": MC}, {"gameVersions": [MC, 6]}):
            with self.subTest(invalid=invalid):
                file = {**tools_file(2), **invalid} if invalid else invalid
                fetch.side_effect = [None, tools_page([tools_file(), file])]
                with self.assertRaisesRegex(RuntimeError, "CFWidget and Curse Tools"):
                    self.plan()

    @patch.object(published, "fetch_json")
    def test_fallback_rejects_incomplete_or_inconsistent_later_page(self, fetch):
        for page in (None, {"data": []}, {"data": {}, "pagination": {}},
                     tools_page([], index=PAGE_SIZE, total=PAGE_SIZE + 1),
                     tools_page([tools_file(1)], index=PAGE_SIZE, total=PAGE_SIZE + 1),
                     tools_page([tools_file(PAGE_SIZE + 1)], total=PAGE_SIZE + 1),
                     tools_page([tools_file(PAGE_SIZE + 1)], index=PAGE_SIZE, total=PAGE_SIZE + 2),
                     tools_page([tools_file(PAGE_SIZE + 1)], index=PAGE_SIZE, total=PAGE_SIZE + 1,
                                resultCount=0),
                     tools_page([tools_file(PAGE_SIZE + 1)], index=PAGE_SIZE, total=PAGE_SIZE + 1,
                                pageSize=str(PAGE_SIZE))):
            with self.subTest(page=page):
                fetch.reset_mock()
                fetch.side_effect = [None, unrelated_page(), page]
                with self.assertRaisesRegex(RuntimeError, "CFWidget and Curse Tools"):
                    self.plan()
                self.assertEqual(fetch.call_count, 3)

    def test_curse_tools_redirect_preserves_https(self):
        legacy = f"{TOOLS_URL}?index=0&pageSize={PAGE_SIZE}"
        destination = legacy.replace("https://", "http://").replace("/v1/cf/", "/v1/")
        handler = published.CurseToolsRedirectHandler()
        result = handler.redirect_request(Request(legacy), None, 302, "Found", {}, destination)
        self.assertEqual(result.full_url, destination.replace("http://", "https://"))
        self.assertIsNone(handler.redirect_request(Request(legacy), None, 302, "Found", {},
                                                   "http://api.curse.tools/elsewhere"))

    @patch("urllib.request.build_opener")
    @patch("urllib.request.urlopen")
    def test_both_providers_fail_without_writing_outputs(self, urlopen, build_opener):
        urlopen.side_effect = TimeoutError("private transport details")
        build_opener.return_value.open.side_effect = HTTPError(
            TOOLS_URL, 503, "private response body", {"Private-Header": "private header"}, None)
        with tempfile.TemporaryDirectory(prefix="df-store-check-") as folder:
            output = Path(folder) / "outputs.txt"
            output.write_text("previous=value\n", encoding="utf-8")
            errors = io.StringIO()
            with patch.dict(os.environ, {"CURSEFORGE_ID": "123", "MODRINTH_ID": "project",
                                         "MODRINTH_TOKEN": "private-token", "MINECRAFT": MC,
                                         "VERSION": VERSION, "GITHUB_OUTPUT": str(output)}, clear=True), \
                    redirect_stderr(errors), self.assertRaises(SystemExit) as stopped:
                runpy.run_path(published.__file__, run_name="__main__")
            self.assertEqual(stopped.exception.code, 1)
            self.assertEqual(output.read_text(encoding="utf-8"), "previous=value\n")
            self.assertIn("CFWidget and Curse Tools", errors.getvalue())
            self.assertNotIn("private", errors.getvalue())
            urlopen.assert_called_once()
            build_opener.return_value.open.assert_called_once()

    @patch.object(published, "fetch_json")
    def test_missing_configuration_never_queries(self, fetch):
        with self.assertRaises(ValueError):
            published.publication_plan("", "project", "token", MC, VERSION, "dimensionalflux")
        fetch.assert_not_called()

    @patch.object(published, "urlopen")
    def test_http_error_does_not_expose_token_or_body(self, request):
        request.side_effect = HTTPError("https://example.test", 401, "private response", {}, None)
        with self.assertRaisesRegex(RuntimeError, "HTTP 401") as error:
            published.fetch_json("https://example.test", {"Authorization": "private-token"})
        self.assertNotIn("private", str(error.exception))

    @patch.object(published, "publication_plan")
    @patch("builtins.print")
    def test_cfwidget_needs_no_curseforge_secret(self, printing, plan):
        plan.return_value = {"curseforge": False, "modrinth": True}
        with tempfile.TemporaryDirectory(prefix="df-store-check-") as folder:
            output = Path(folder) / "outputs.txt"
            with patch.dict(os.environ, {"CURSEFORGE_ID": "123", "MODRINTH_ID": "project",
                                         "MODRINTH_TOKEN": "token", "MINECRAFT": MC,
                                         "VERSION": VERSION, "GITHUB_OUTPUT": str(output)}, clear=True):
                published.main()
            self.assertEqual(plan.call_args.args, ("123", "project", "token", MC, VERSION,
                                                   "dimensionalflux"))
            self.assertEqual(output.read_text(), "curseforge=false\nmodrinth=true\n")


if __name__ == "__main__":
    unittest.main()

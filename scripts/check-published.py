"""Read store APIs before uploading; never publish when lookup fails."""

from http.client import HTTPException
import json
import os
from pathlib import Path
import re
import sys
from urllib.error import HTTPError
from urllib.parse import quote, urlencode
from urllib.request import HTTPRedirectHandler, Request, build_opener, urlopen


CURSE_TOOLS_BASE = "https://api.curse.tools/v1/cf/mods/"
CURSE_TOOLS_PAGE_SIZE = 50
CURSE_TOOLS_INDEX_LIMIT = 10_000


class CurseToolsRedirectHandler(HTTPRedirectHandler):
    def redirect_request(self, request, response, code, message, headers, new_url):
        # The legacy route redirects to /v1/mods/ using http in Location.
        canonical = request.full_url.replace("/v1/cf/mods/", "/v1/mods/", 1)
        if request.full_url.startswith(CURSE_TOOLS_BASE) and new_url in (
                canonical, canonical.replace("https://", "http://", 1)):
            return super().redirect_request(request, response, code, message, headers, canonical)
        return None


def fetch_json(url, headers, *, open_url=None):
    request = Request(url, headers={"User-Agent": "DimensionalFlux/release-check", **headers})
    try:
        with (open_url or urlopen)(request, timeout=30) as response:
            if response.status != 200:
                raise RuntimeError(f"Store lookup failed (HTTP {response.status}); upload stopped")
            return json.load(response)
    except HTTPError as error:
        raise RuntimeError(f"Store lookup failed (HTTP {error.code}); upload stopped") from None
    except (OSError, HTTPException, ValueError):
        raise RuntimeError("Store lookup failed; upload stopped") from None


def matches_name(value, publish_version):
    return isinstance(value, str) and value.removeprefix("v") == publish_version.removeprefix("v")


def valid_file_fields(display, name, versions):
    return (isinstance(display, str) and bool(display.strip())
            and isinstance(name, str) and bool(name.strip())
            and isinstance(versions, list)
            and all(isinstance(value, str) and value.strip() for value in versions))


def curseforge_file_matches(display, name, versions, minecraft, publish_version, filename):
    return minecraft in versions and "NeoForge" in versions and (
        matches_name(display, publish_version) or name == filename)


def cfwidget_exists(project, minecraft, publish_version, filename):
    result = fetch_json(f"https://api.cfwidget.com/{quote(project, safe='')}", {})
    if (not isinstance(result, dict) or type(result.get("id")) is not int
            or result["id"] != int(project)):
        raise ValueError("Invalid CFWidget project")
    files = result.get("files")
    if not isinstance(files, list):
        raise ValueError("Invalid CFWidget file list")
    # Validate the whole response before allowing either store to upload.
    for file in files:
        if not isinstance(file, dict) or not valid_file_fields(
                file.get("display"), file.get("name"), file.get("versions")):
            raise ValueError("Invalid CFWidget file")
    return any(curseforge_file_matches(file["display"], file["name"], file["versions"],
                                      minecraft, publish_version, filename) for file in files)


def curse_tools_exists(project, minecraft, publish_version, filename):
    project_id = int(project)
    url = f"{CURSE_TOOLS_BASE}{quote(project, safe='')}/files"
    opener = build_opener(CurseToolsRedirectHandler())
    index = 0
    total = None
    seen_ids = set()
    while index + CURSE_TOOLS_PAGE_SIZE <= CURSE_TOOLS_INDEX_LIMIT:
        query = urlencode({"index": index, "pageSize": CURSE_TOOLS_PAGE_SIZE})
        result = fetch_json(f"{url}?{query}", {}, open_url=opener.open)
        if not isinstance(result, dict):
            raise ValueError("Invalid Curse Tools response")
        files = result.get("data")
        pagination = result.get("pagination")
        if not isinstance(files, list) or not isinstance(pagination, dict):
            raise ValueError("Invalid Curse Tools file list or pagination")
        page_index, page_size, count, page_total = (
            pagination.get(key) for key in ("index", "pageSize", "resultCount", "totalCount"))
        if (any(type(value) is not int for value in (page_index, page_size, count, page_total))
                or page_index != index or page_size != CURSE_TOOLS_PAGE_SIZE
                or page_total < index or (total is not None and page_total != total)
                or count != len(files) or count != min(page_size, page_total - index)):
            raise ValueError("Inconsistent Curse Tools pagination")
        total = page_total
        for file in files:
            if (not isinstance(file, dict) or type(file.get("id")) is not int
                    or file["id"] <= 0 or file["id"] in seen_ids
                    or type(file.get("modId")) is not int or file["modId"] != project_id
                    or not valid_file_fields(file.get("displayName"), file.get("fileName"),
                                             file.get("gameVersions"))
                    or not file["gameVersions"]):
                raise ValueError("Invalid Curse Tools file")
            seen_ids.add(file["id"])
        if any(curseforge_file_matches(file["displayName"], file["fileName"], file["gameVersions"],
                                      minecraft, publish_version, filename) for file in files):
            return True
        index += count
        if index == total:
            return False
    raise ValueError("Curse Tools pagination exceeded the API limit")


def curseforge_exists(project, minecraft, publish_version, filename):
    try:
        return cfwidget_exists(project, minecraft, publish_version, filename)
    except (RuntimeError, ValueError):
        try:
            return curse_tools_exists(project, minecraft, publish_version, filename)
        except (RuntimeError, ValueError):
            raise RuntimeError("CurseForge lookup failed with both CFWidget and Curse Tools.") from None


def modrinth_exists(project, token, minecraft, publish_version, filename):
    query = urlencode({"loaders": json.dumps(["neoforge"]), "game_versions": json.dumps([minecraft]),
                       "include_changelog": "false"})
    versions = fetch_json(f"https://api.modrinth.com/v2/project/{quote(project, safe='')}/version?{query}",
                          {"Authorization": token})
    if not isinstance(versions, list):
        raise ValueError("Invalid Modrinth version list")
    for version in versions:
        if minecraft in version["game_versions"] and "neoforge" in version["loaders"] and (
                matches_name(version["version_number"], publish_version) or
                any(file["filename"] == filename for file in version["files"])):
            return True
    return False


def publication_plan(curseforge_id, modrinth_id, token, minecraft, version, mod_id):
    if not all((curseforge_id, modrinth_id, token, minecraft, version, mod_id)):
        raise ValueError("Missing store lookup configuration")
    if not curseforge_id.isdecimal() or not re.fullmatch(r"[A-Za-z0-9_-]+", modrinth_id):
        raise ValueError("Invalid store project ID")
    publish_version = f"v{version}+{minecraft}"
    filename = f"dimensional-flux-{version}+{minecraft}.jar"
    # Finish both reads before emitting any outputs.
    curseforge = curseforge_exists(curseforge_id, minecraft, publish_version, filename)
    modrinth = modrinth_exists(modrinth_id, token, minecraft, publish_version, filename)
    return {"curseforge": not curseforge, "modrinth": not modrinth}


def main():
    properties = dict(line.split("=", 1) for line in Path("gradle.properties").read_text().splitlines()
                      if "=" in line and not line.startswith("#"))
    plan = publication_plan(
        os.environ.get("CURSEFORGE_ID", ""),
        *(os.environ.get(key, "") for key in ("MODRINTH_ID", "MODRINTH_TOKEN", "MINECRAFT", "VERSION")),
        properties["mod_id"])
    output = "".join(f"{store}={str(publish).lower()}\n" for store, publish in plan.items())
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as file:
        file.write(output)
    for store, publish in plan.items():
        print(f"{store}: {'missing; publish' if publish else 'already exists; skip'}")


if __name__ == "__main__":
    try:
        main()
    except (RuntimeError, ValueError, KeyError, OSError) as error:
        # Do not echo HTTP response bodies or authentication headers.
        reason = str(error) if isinstance(error, RuntimeError) else "Invalid store response or configuration."
        print(f"::error::Could not verify existing store versions. {reason} No upload was started.",
              file=sys.stderr)
        sys.exit(1)

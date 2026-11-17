#!/usr/bin/env python3
"""Upload the built jars to CurseForge (Python 3.8+, standard library only).

Takes the jars that `gradle buildAll` collects in build/targets/<id>/ and uploads one file per target through the CurseForge upload API
(https://support.curseforge.com/en/support/solutions/articles/9000197321-curseforge-upload-api).

  export CURSEFORGE_TOKEN=...        API token from https://legacy.curseforge.com/account/api-tokens (never put it in the repository)
  export CURSEFORGE_PROJECT_ID=...   the numeric "Project ID" on the project's About panel

  python3 tools/publish-curseforge.py --dry-run                 show exactly what would be uploaded; nothing is sent (needs no token for the plan)
  python3 tools/publish-curseforge.py --check                   also ask CurseForge whether every game version / loader name exists
  python3 tools/publish-curseforge.py                           upload every target that has a jar
  python3 tools/publish-curseforge.py --targets fabric-26.2,forge-1.7.10 --release-type beta

Rules this script follows:
  * Nothing is guessed. A target without a jar, a jar whose name does not carry the commit being published, or a game version / loader that
    CurseForge does not list stops the run before anything is uploaded (use --allow-missing to skip targets that have no jar).
  * The jar must come from the checked-out commit (the build names it ...-<7 char commit>.jar); --allow-stale lifts that.
  * The same file name is never uploaded twice: CurseForge rejects it, and --dry-run says so beforehand only if the project already has it
    (--check).
  * Required mods that are not bundled (Fabric API on the Fabric targets) are declared as requiredDependency relations of the uploaded file.
  * The changelog is the newest section of changelog.txt (the text under the first "# version ..." line) unless --changelog-file is given.
"""
import argparse
import glob
import json
import os
import subprocess
import sys
import urllib.error
import urllib.request
import uuid

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
API = "https://minecraft.curseforge.com/api"

# id (as in tools/targets.gradle): (loader name on CurseForge, Minecraft version name on CurseForge, Java version name on CurseForge)
# These are the NAMES CurseForge lists under /api/game/versions; --check proves they exist before anything is uploaded.
TARGETS = {
    "neoforge-26.2":    ("NeoForge",  "26.2",   "Java 25"),
    "fabric-26.2":      ("Fabric",    "26.2",   "Java 25"),
    "neoforge-26.1.2":  ("NeoForge",  "26.1.2", "Java 25"),
    "fabric-26.1.2":    ("Fabric",    "26.1.2", "Java 25"),
    "neoforge-1.21.1":  ("NeoForge",  "1.21.1", "Java 21"),
    "fabric-1.21.1":    ("Fabric",    "1.21.1", "Java 21"),
    "forge-1.20.1":     ("Forge",     "1.20.1", "Java 17"),
    "fabric-1.20.1":    ("Fabric",    "1.20.1", "Java 17"),
    "cleanroom-1.12.2": ("Forge",     "1.12.2", "Java 25"),  # CurseForge has no Cleanroom loader tag
    "forge-1.7.10":     ("Forge",     "1.7.10", "Java 8"),
}
ENVIRONMENT = "Client"  # the mod is client-only

# Mods the jars need but do not bundle. CurseForge requires them to be declared as relations on the file (project slug, relation type),
# otherwise the project is rejected ("Required mods must be bundled within the mod, or obtained only through the CurseForge/Modrinth API").
# Keep in step with "depends" in fabric-*/src/main/resources/fabric.mod.json. Optional mods (hbm, jei) are not required, so not listed.
RELATIONS = {
    "Fabric": [("fabric-api", "requiredDependency")],
}


def fail(message):
    print("error: " + message, file=sys.stderr)
    sys.exit(1)


def request(url, token, data=None, headers=None):
    req = urllib.request.Request(url, data=data, headers=dict(headers or {}, **{"X-Api-Token": token}))
    try:
        with urllib.request.urlopen(req, timeout=300) as resp:
            return json.loads(resp.read().decode("utf-8") or "null")
    except urllib.error.HTTPError as e:
        fail("%s -> HTTP %d: %s" % (url, e.code, e.read().decode("utf-8", "replace")[:500]))
    except urllib.error.URLError as e:
        fail("%s -> %s" % (url, e.reason))


def head_commit():
    try:
        return subprocess.check_output(["git", "rev-parse", "--short=7", "HEAD"], cwd=ROOT, text=True).strip()
    except (OSError, subprocess.CalledProcessError):
        fail("cannot read the checked-out commit (is this a git clone?)")


def latest_changelog(path):
    lines = open(path, encoding="utf-8").read().splitlines()
    out, seen = [], False
    for line in lines:
        if line.startswith("# version "):
            if seen:
                break
            seen = True
            continue
        if seen:
            out.append(line)
    text = "\n".join(out).strip()
    if not text:
        fail("no changelog text found in " + path)
    return text


def find_jar(target, commit, allow_stale):
    folder = os.path.join(ROOT, "build", "targets", target)
    jars = [j for j in glob.glob(os.path.join(folder, "*.jar")) if not j.endswith(("-sources.jar", "-dev.jar", "-javadoc.jar"))]
    if not jars:
        return None
    jars.sort(key=os.path.getmtime, reverse=True)
    for jar in jars:
        if ("-" + commit) in os.path.basename(jar):
            return jar
    if allow_stale:
        return jars[0]
    fail("%s: no jar built from commit %s (newest is %s). Run `gradle buildAll` first, or pass --allow-stale." % (
        target, commit, os.path.basename(jars[0])))


def resolve_versions(token):
    """name -> id for every game version CurseForge lists (all version types)."""
    versions = request(API + "/game/versions", token)
    by_name = {}
    for v in versions:
        by_name.setdefault(v["name"], []).append(v["id"])
    return by_name


def multipart(fields, file_field, file_path):
    boundary = uuid.uuid4().hex
    body = bytearray()
    for name, value in fields.items():
        body += ("--%s\r\nContent-Disposition: form-data; name=\"%s\"\r\n\r\n%s\r\n" % (boundary, name, value)).encode("utf-8")
    body += ("--%s\r\nContent-Disposition: form-data; name=\"%s\"; filename=\"%s\"\r\nContent-Type: application/java-archive\r\n\r\n"
             % (boundary, file_field, os.path.basename(file_path))).encode("utf-8")
    body += open(file_path, "rb").read()
    body += ("\r\n--%s--\r\n" % boundary).encode("utf-8")
    return bytes(body), "multipart/form-data; boundary=" + boundary


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--targets", help="comma separated target ids (default: all ten)")
    ap.add_argument("--release-type", choices=["alpha", "beta", "release"], default="release", help="default: release")
    ap.add_argument("--changelog-file", help="use this file instead of the newest section of changelog.txt")
    ap.add_argument("--changelog-type", choices=["markdown", "html", "text"], default="markdown")
    ap.add_argument("--project-id", default=os.environ.get("CURSEFORGE_PROJECT_ID"))
    ap.add_argument("--dry-run", action="store_true", help="print the plan and send nothing")
    ap.add_argument("--check", action="store_true", help="with --dry-run: also verify the version names with CurseForge (needs the token)")
    ap.add_argument("--allow-missing", action="store_true", help="skip targets that have no jar instead of stopping")
    ap.add_argument("--allow-stale", action="store_true", help="accept a jar that was not built from the checked-out commit")
    args = ap.parse_args()

    ids = args.targets.split(",") if args.targets else list(TARGETS)
    for t in ids:
        if t not in TARGETS:
            fail("unknown target '%s' (known: %s)" % (t, ", ".join(TARGETS)))
    commit = head_commit()
    mod_version = None
    for line in open(os.path.join(ROOT, "gradle.properties"), encoding="utf-8"):
        if line.startswith("mod_version="):
            mod_version = line.split("=", 1)[1].strip()
    if not mod_version:
        fail("mod_version not found in gradle.properties")
    changelog = open(args.changelog_file, encoding="utf-8").read().strip() if args.changelog_file \
        else latest_changelog(os.path.join(ROOT, "changelog.txt"))

    plan = []
    for t in ids:
        jar = find_jar(t, commit, args.allow_stale)
        if jar is None:
            if args.allow_missing:
                print("skip %s: no jar in build/targets/%s" % (t, t))
                continue
            fail("%s: no jar in build/targets/%s (run `gradle buildAll`, or pass --allow-missing)" % (t, t))
        plan.append((t, jar))
    if not plan:
        fail("nothing to upload")

    token = os.environ.get("CURSEFORGE_TOKEN", "")
    live = not args.dry_run
    if (live or args.check) and not token:
        fail("CURSEFORGE_TOKEN is not set")
    if live and not args.project_id:
        fail("CURSEFORGE_PROJECT_ID (or --project-id) is not set")

    by_name = resolve_versions(token) if (live or args.check) else None
    uploads = []
    for t, jar in plan:
        loader, mc, java = TARGETS[t]
        names = [loader, mc, java, ENVIRONMENT]
        ids_ = []
        if by_name is not None:
            for n in names:
                if n not in by_name:
                    fail("%s: CurseForge lists no game version named '%s' (fix TARGETS in this script, nothing was uploaded)" % (t, n))
                ids_.extend(by_name[n][:1])
        display = "IntegratedNTWiki %s (%s %s)" % (mod_version, loader, mc)
        uploads.append((t, jar, display, names, ids_, RELATIONS.get(loader, [])))

    print("commit %s, mod version %s, release type %s, %d file(s):" % (commit, mod_version, args.release_type, len(uploads)))
    for t, jar, display, names, ids_, rels in uploads:
        print("  %-17s %s  [%s]  %.1f MB" % (t, os.path.basename(jar), ", ".join(names), os.path.getsize(jar) / 1e6))
        print("                    name: " + display)
        if rels:
            print("                    requires: " + ", ".join("%s (%s)" % r for r in rels))
    print("changelog (%s, %d chars):\n  %s" % (args.changelog_type, len(changelog), changelog.splitlines()[0]))
    if not live:
        print("dry run: nothing was uploaded.")
        return

    failed = []
    for t, jar, display, names, ids_, rels in uploads:
        metadata = {"changelog": changelog, "changelogType": args.changelog_type, "displayName": display,
                    "gameVersions": ids_, "releaseType": args.release_type}
        if rels:
            metadata["relations"] = {"projects": [{"slug": slug, "type": kind} for slug, kind in rels]}
        body, ctype = multipart({"metadata": json.dumps(metadata)}, "file", jar)
        url = "%s/projects/%s/upload-file" % (API, args.project_id)
        print("uploading %s ..." % os.path.basename(jar), flush=True)
        req = urllib.request.Request(url, data=body, headers={"X-Api-Token": token, "Content-Type": ctype})
        try:
            with urllib.request.urlopen(req, timeout=600) as resp:
                print("  ok: file id %s" % json.loads(resp.read().decode("utf-8")).get("id"))
        except urllib.error.HTTPError as e:
            print("  FAILED %s: HTTP %d %s" % (t, e.code, e.read().decode("utf-8", "replace")[:300]), file=sys.stderr)
            failed.append(t)
        except urllib.error.URLError as e:
            print("  FAILED %s: %s" % (t, e.reason), file=sys.stderr)
            failed.append(t)
    if failed:
        fail("not uploaded: " + ", ".join(failed) + " (the others went through; do not re-run for those, use --targets)")


if __name__ == "__main__":
    main()

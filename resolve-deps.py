#!/usr/bin/env python3
"""Minimal Maven dependency resolver using curl (Java TCP is blocked in this sandbox).
Downloads pom+jar for compile/runtime/test dependencies of the banking project
into /tmp/m2repo, following parent poms and dependencyManagement (incl. BOM imports).
Jackson is pinned to 2.17.2 (Spring Boot 3.3's version): jjwt's older 2.12
would otherwise win by proximity and break Spring Boot 3.3 (missing EnumFeature).
Run: python3 ~/workspace/tools/resolve-deps.py
Output: /tmp/classpath.txt (colon-separated jars)"""
import os, re, subprocess
import xml.etree.ElementTree as ET

BASE = "https://repo.maven.apache.org/maven2"
REPO = "/tmp/m2repo"
PROJECT_POM = "/home/hatch/workspace/daily-task-manager-spring-boot/pom.xml"
PINNED = {
    ("com.fasterxml.jackson.core", "jackson-core"): "2.17.2",
    ("com.fasterxml.jackson.core", "jackson-annotations"): "2.17.2",
    ("com.fasterxml.jackson.core", "jackson-databind"): "2.17.2",
}
os.makedirs(REPO, exist_ok=True)

def curl(url, out=None):
    cmd = ["curl", "-sL", "--fail", url]
    if out:
        cmd += ["-o", out]
        return subprocess.run(cmd, capture_output=True, text=True).returncode == 0
    r = subprocess.run(cmd, capture_output=True, text=True)
    return r.stdout if r.returncode == 0 else None

def path_for(g, a, v, ext):
    return f"{REPO}/{g.replace('.', '/')}/{a}/{v}/{a}-{v}.{ext}"

def fetch_pom(g, a, v):
    p = path_for(g, a, v, "pom")
    if os.path.exists(p):
        return p
    os.makedirs(os.path.dirname(p), exist_ok=True)
    if not curl(f"{BASE}/{g.replace('.', '/')}/{a}/{v}/{a}-{v}.pom", p):
        if os.path.exists(p): os.remove(p)
        return None
    return p

def strip_ns(tag):
    return tag.split('}', 1)[-1] if '}' in tag else tag

def children(elem, name):
    return [c for c in list(elem) if strip_ns(c.tag) == name]

def child(elem, name):
    for c in list(elem):
        if strip_ns(c.tag) == name:
            return c
    return None

def text(elem):
    return (elem.text or "").strip() if elem is not None else ""

def parse_pom(p):
    tree = ET.parse(p)
    root = tree.getroot()
    data = {"properties": {}, "management": {}, "management_imports": [], "dependencies": [],
            "parent": None, "packaging": "jar",
            "groupId": text(child(root, "groupId")), "artifactId": text(child(root, "artifactId")),
            "version": text(child(root, "version"))}
    props = child(root, "properties")
    if props is not None:
        for c in list(props):
            data["properties"][strip_ns(c.tag)] = (c.text or "").strip()
    par = child(root, "parent")
    if par is not None:
        data["parent"] = (text(child(par, "groupId")), text(child(par, "artifactId")), text(child(par, "version")))
    dm = child(root, "dependencyManagement")
    if dm is not None:
        deps = child(dm, "dependencies")
        if deps is not None:
            for d in children(deps, "dependency"):
                g, a, v = text(child(d, "groupId")), text(child(d, "artifactId")), text(child(d, "version"))
                if text(child(d, "scope")) == "import" and text(child(d, "type")) == "pom":
                    if g and a and v:
                        data["management_imports"].append((g, a, v))
                elif g and a and v:
                    data["management"][(g, a)] = v
    deps = child(root, "dependencies")
    if deps is not None:
        for d in children(deps, "dependency"):
            g, a = text(child(d, "groupId")), text(child(d, "artifactId"))
            excls = set()
            ex = child(d, "exclusions")
            if ex is not None:
                for e in children(ex, "exclusion"):
                    excls.add((text(child(e, "groupId")), text(child(e, "artifactId"))))
            if g and a:
                data["dependencies"].append({"groupId": g, "artifactId": a, "version": text(child(d, "version")),
                    "scope": text(child(d, "scope")) or "compile", "optional": text(child(d, "optional")) == "true",
                    "type": text(child(d, "type")) or "jar", "exclusions": excls})
    pkg = child(root, "packaging")
    if pkg is not None and pkg.text:
        data["packaging"] = pkg.text.strip()
    return data

def resolve_props(s, props):
    for _ in range(10):
        m = re.search(r"\$\{([^}]+)\}", s)
        if not m:
            break
        s = s.replace(m.group(0), props.get(m.group(1), ""))
    return s

def effective_pom(g, a, v, depth=0):
    if depth > 12:
        return {"properties": {}, "management": {}, "dependencies": []}
    p = fetch_pom(g, a, v)
    if not p:
        return None
    data = parse_pom(p)
    merged = {"properties": {}, "management": {}, "dependencies": []}
    if data["parent"]:
        pg, pa, pv = data["parent"]
        pv = resolve_props(pv, data["properties"])
        parent_eff = effective_pom(pg, pa, pv, depth + 1)
        if parent_eff:
            merged["properties"].update(parent_eff["properties"])
            merged["management"].update(parent_eff["management"])
    merged["properties"].update(data["properties"])
    merged["properties"]["project.groupId"] = data["groupId"] or merged["properties"].get("project.groupId", "")
    merged["properties"]["project.version"] = data["version"] or merged["properties"].get("project.version", "")
    merged["properties"]["project.artifactId"] = data["artifactId"]
    for (bg, ba, bv) in data["management_imports"]:
        bom = effective_pom(bg, ba, resolve_props(bv, merged["properties"]), depth + 1)
        if bom:
            for k, val in bom["management"].items():
                merged["management"].setdefault(k, val)
            for k, val in bom["properties"].items():
                merged["properties"].setdefault(k, val)
    for k, val in data["management"].items():
        merged["management"][k] = val
    merged["dependencies"] = data["dependencies"]
    merged["packaging"] = data["packaging"]
    return merged

def main():
    proj = parse_pom(PROJECT_POM)
    pg, pa, pv = proj["parent"]
    parent_eff = effective_pom(pg, pa, pv)
    props = dict(parent_eff["properties"]); props.update(proj["properties"])
    management = dict(parent_eff["management"]); management.update(proj["management"])
    resolved, queue, order = {}, [], []
    for d in proj["dependencies"]:
        queue.append((d, True))
    while queue:
        dep, is_direct = queue.pop(0)
        g, a, scope = dep["groupId"], dep["artifactId"], dep["scope"]
        if not is_direct:
            if scope in ("test", "provided") or dep["optional"]:
                continue
            if scope not in ("compile", "runtime"):
                continue
        v = dep["version"] or management.get((g, a))
        if not v:
            print(f"NO VERSION for {g}:{a}", flush=True); continue
        v = resolve_props(v, props)
        if (g, a) in PINNED:
            v = PINNED[(g, a)]
        if (g, a) in resolved:
            continue
        resolved[(g, a)] = v
        order.append((g, a, v))
        eff = effective_pom(g, a, v)
        if eff is None:
            print(f"NO POM for {g}:{a}:{v}", flush=True); continue
        sub_props = dict(props); sub_props.update(eff["properties"])
        sub_mgmt = dict(management); sub_mgmt.update(eff["management"])
        for sub in eff["dependencies"]:
            sg = resolve_props(sub["groupId"], sub_props)
            sa = resolve_props(sub["artifactId"], sub_props)
            if (sg, sa) in dep["exclusions"]:
                continue
            sv = sub["version"] or sub_mgmt.get((sg, sa))
            if sv:
                sv = resolve_props(sv, sub_props)
            sub2 = dict(sub); sub2["groupId"] = sg; sub2["artifactId"] = sa; sub2["version"] = sv or ""
            if not is_direct and scope == "runtime" and sub2["scope"] == "compile":
                sub2["scope"] = "runtime"
            queue.append((sub2, False))
    print(f"Resolved {len(order)} artifacts", flush=True)
    missing = []
    for g, a, v in order:
        p = fetch_pom(g, a, v)
        if not p:
            missing.append(f"{g}:{a}:{v} pom"); continue
        if parse_pom(p)["packaging"] == "pom":
            continue
        jar = path_for(g, a, v, "jar")
        if not os.path.exists(jar):
            os.makedirs(os.path.dirname(jar), exist_ok=True)
            if not curl(f"{BASE}/{g.replace('.', '/')}/{a}/{v}/{a}-{v}.jar", jar):
                if os.path.exists(jar): os.remove(jar)
                missing.append(f"{g}:{a}:{v} jar")
    print("Missing:", missing, flush=True)
    jars = [path_for(g, a, v, "jar") for g, a, v in order if os.path.exists(path_for(g, a, v, "jar"))]
    with open("/tmp/classpath.txt", "w") as f:
        f.write(":".join(jars))
    print(f"Jars on classpath: {len(jars)}", flush=True)

if __name__ == "__main__":
    main()

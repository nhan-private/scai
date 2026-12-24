// Program run in the Framer project (Framer MCP "exec") to place one board. Replace REF, BOARD, PAGE and PREFIX.
// It reads the generated JSON from this repository, creates missing colour styles and inserts the nodes.
// @step Đặt bảng BOARD
const { tree } = api;
const base = "https://raw.githubusercontent.com/nhan-private/scai/REF/tools/design/framer/boards/";
const get = async (f) => (await fetch(base + f)).json();
const comp = "codeFile/Vh9rnRY:default";
const tokens = {};
for (const t of tree.getNodesOfTypes("ColorStyleTokenNode")) tokens[t.name.replace("Tối/", "dark.").replace("Sáng/", "light.")] = tree.token(t.id);
for (const [name, value] of await get("colors.json")) if (!tokens[name]) {
  const id = "tk_" + name.replace(".", "_");
  tree.insert("ColorStyleTokenNode", id, { name: name.replace("dark.", "Tối/").replace("light.", "Sáng/"), light: value, dark: value });
  tokens[name] = tree.token(id);
}
const type = { F: "FrameNode", T: "RichTextNode", S: "SVGNode", I: "ComponentInstanceNode" };
let n = 0;
const val = (v) => (typeof v === "string" && v[0] === "@" ? tokens[v.slice(1)] : v);
const put = (node, parent) => {
  const { controls, ...rest } = node.p, id = "PREFIX" + ++n, props = { parent, name: node.n };
  for (const k in rest) props[k] = val(rest[k]);
  if (controls) { props.component = comp; for (const k in controls) props["$control__" + k] = controls[k]; }
  tree.insert(type[node.t], id, props);
  node.c.forEach((c) => put(c, id));
  return id;
};
tree.insert("DesignPageNode", "PREFIXpage", { parent: tree.root, name: "PAGE" });
const top = put(await get("BOARD.json"), "PREFIXpage");
const shot = await tree.screenshot(top);
return { nodes: n, top, shot };

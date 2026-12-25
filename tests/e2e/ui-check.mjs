/**
 * prompt-forge 测试台识图验收：DOM 断言 + 几何审计，不看任何截图
 *
 * 检查项：
 *  1. 页面可达、三面板结构存在
 *  2. 390px 与 1280px 双视口无横向溢出（document + 内部容器）
 *  3. 全部按钮 elementFromPoint 命中（先 scrollIntoView，视口外不误判）
 *  4. 面板 bounding box 两两无重叠
 *  5. 单条优化全流程：评分曲线渲染（cbar ≥ 2）+ 最终 prompt 文本非空
 *  6. LLM05 注入防线：prompt 里塞 script/img 注入载荷，优化完成后
 *     断言渲染区无 script/img 元素、注入脚本未执行（window.__pwned 未定义）
 *
 * 竞技场/跑批按钮只断言存在（全流程已 curl 实测，识图不重复烧 token）
 * 运行: node tests/e2e/ui-check.mjs
 */
import puppeteer from "puppeteer-core";

const URL_ = "http://127.0.0.1:9100/";
let passed = 0, failed = 0;
const ok = (name) => { passed++; console.log(`  [PASS] ${name}`); };
const bad = (name, detail) => { failed++; console.log(`  [FAIL] ${name}${detail ? " — " + detail : ""}`); };

const browser = await puppeteer.launch({
  executablePath: "/usr/bin/chromium",
  headless: "new",
  args: ["--no-sandbox", "--disable-dev-shm-usage"],
});

async function overflowCheck(page, width, height, tag) {
  await page.setViewport({ width, height });
  await new Promise(r => setTimeout(r, 300));
  const { docLeak, innerLeaks } = await page.evaluate(() => {
    const doc = document.scrollingElement;
    return {
      docLeak: doc.scrollWidth - doc.clientWidth,
      innerLeaks: [...document.querySelectorAll("*")]
        .filter(el => !["INPUT", "TEXTAREA"].includes(el.tagName)
                   && el.scrollWidth - el.clientWidth > 2
                   && !["auto", "scroll"].includes(getComputedStyle(el).overflowX))
        .map(el => el.tagName + "." + el.className),
    };
  });
  if (docLeak <= 0 && innerLeaks.length === 0) ok(`无横向溢出 @${tag}`);
  else bad(`无横向溢出 @${tag}`, `docLeak=${docLeak}px inner=[${innerLeaks.join(",")}]`);
}

async function clickTargets(page, tag) {
  const misses = await page.evaluate(() => {
    const out = [];
    for (const btn of document.querySelectorAll("button")) {
      btn.scrollIntoView({ block: "center" });
      const r = btn.getBoundingClientRect();
      if (r.width === 0 || r.height === 0) { out.push(btn.id + "(zero)"); continue; }
      const hit = document.elementFromPoint(r.left + r.width / 2, r.top + r.height / 2);
      if (!hit || !(hit === btn || btn.contains(hit) || hit.contains(btn))) {
        out.push(btn.id + "(covered)");
      }
    }
    return out;
  });
  if (misses.length === 0) ok(`按钮点击目标命中 @${tag}`);
  else bad(`按钮点击目标命中 @${tag}`, misses.join("; "));
}

async function panelOverlap(page, tag) {
  const overlaps = await page.evaluate(() => {
    const panels = [...document.querySelectorAll(".panel")].map(p => {
      const r = p.getBoundingClientRect();
      return { t: p.querySelector("h2")?.textContent?.slice(0, 8) || "?", r };
    });
    const out = [];
    for (let i = 0; i < panels.length; i++)
      for (let j = i + 1; j < panels.length; j++) {
        const a = panels[i].r, b = panels[j].r;
        const ix = Math.max(0, Math.min(a.right, b.right) - Math.max(a.left, b.left));
        const iy = Math.max(0, Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top));
        if (ix * iy > 4) out.push(panels[i].t + "×" + panels[j].t);
      }
    return out;
  });
  if (overlaps.length === 0) ok(`面板无重叠 @${tag}`);
  else bad(`面板无重叠 @${tag}`, overlaps.join("; "));
}

try {
  const page = await browser.newPage();
  await page.goto(URL_, { waitUntil: "networkidle2", timeout: 20000 });

  // 1. 结构
  const struct = await page.evaluate(() => ({
    title: document.querySelector("h1")?.textContent || "",
    panels: document.querySelectorAll(".panel").length,
    buttons: [...document.querySelectorAll("button")].map(b => b.id),
  }));
  if (struct.title.includes("Prompt Forge") && struct.panels === 3
      && ["btnRun", "btnArena", "btnBatch"].every(id => struct.buttons.includes(id))) {
    ok("标题 + 三面板 + 三按钮");
  } else bad("标题 + 三面板 + 三按钮", JSON.stringify(struct));

  // 2/3/4. 几何审计
  await overflowCheck(page, 390, 844, "390px");
  await clickTargets(page, "390px");
  await panelOverlap(page, "390px");
  await overflowCheck(page, 1280, 900, "1280px");
  await clickTargets(page, "1280px");
  await panelOverlap(page, "1280px");

  // 5/6. 单条优化全流程 + 注入防线
  await page.evaluate(() => {
    document.getElementById("prompt").value =
      '<script>window.__pwned=1</script><img src=x onerror="window.__pwned=1">帮我写个登录接口';
  });
  await page.click("#btnRun");
  await page.waitForFunction(() => document.querySelectorAll("#runOut .cbar").length >= 2,
    { timeout: 180000, polling: 2000 })
    .then(() => ok("评分曲线渲染（cbar ≥ 2）"))
    .catch(() => bad("评分曲线渲染（cbar ≥ 2）"));

  const finalText = await page.$eval("#runOut .final", el => el.textContent).catch(() => "");
  if (finalText && finalText.length > 50) ok("最终 prompt 文本非空");
  else bad("最终 prompt 文本非空", "len=" + finalText.length);

  const injection = await page.evaluate(() => ({
    pwned: typeof window.__pwned !== "undefined",
    scripts: document.querySelectorAll("#runOut script").length,
    imgs: document.querySelectorAll("#runOut img").length,
  }));
  if (!injection.pwned && injection.scripts === 0 && injection.imgs === 0) {
    ok("LLM05 注入防线：无脚本执行、渲染区无 script/img 元素（textContent 铁律）");
  } else bad("LLM05 注入防线", JSON.stringify(injection));

} catch (e) {
  bad("E2E 执行中断", String(e).slice(0, 200));
} finally {
  await browser.close();
}

console.log(`\n===== 识图验收: ${passed} passed, ${failed} failed =====`);
process.exit(failed === 0 ? 0 : 1);

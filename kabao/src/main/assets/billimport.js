/* 卡包記賬 — bank statement import.
   Reads CSV / Excel / PDF / screenshots on the phone and turns them into rows
   {date:'YYYY-MM-DD', amt:Number>0, kind:'expense'|'income', desc, cat}.
   The parsing part (BI.*) is plain functions with no DOM, so it can be tested on its own. */
"use strict";
(function (root) {
const BI = {};

/* ---------- text helpers ---------- */
const T2S = {"額":"额","帳":"账","賬":"账","餘":"余","說":"说","時":"时","間":"间","對":"对","貸":"贷","記":"记","類":"类","業":"业",
  "戶":"户","號":"号","幣":"币","單":"单","進":"进","態":"态","備":"备","註":"注","總":"总","紀":"纪","錄":"录","價":"价","額":"额",
  "務":"务","費":"费","轉":"转","帳":"账","項":"项","發":"发","筆":"笔","開":"开","關":"关","聯":"联","購":"购","摘":"摘","資":"资",
  "銀":"银","後":"后","與":"与","應":"应","來":"来","細":"细","種":"种","稱":"称","額":"额","條":"条"};
BI.simp = s => String(s == null ? "" : s).replace(/[\u4e00-\u9fff]/g, c => T2S[c] || c);
BI.norm = s => BI.simp(s).replace(/[\s\u3000\u00a0]/g, "").replace(/（/g, "(").replace(/）/g, ")").toLowerCase();
const p2 = n => String(n).padStart(2, "0");
const ymd = (y, m, d) => {
  if (!(y >= 1990 && y <= 2100 && m >= 1 && m <= 12 && d >= 1 && d <= 31)) return null;
  const dt = new Date(y, m - 1, d); if (dt.getMonth() !== m - 1) return null;
  return y + "-" + p2(m) + "-" + p2(d);
};

/* ---------- bytes -> text ---------- */
BI.decodeText = function (u8) {
  if (u8[0] === 0xEF && u8[1] === 0xBB && u8[2] === 0xBF) return new TextDecoder("utf-8").decode(u8.subarray(3));
  if (u8[0] === 0xFF && u8[1] === 0xFE) return new TextDecoder("utf-16le").decode(u8.subarray(2));
  if (u8[0] === 0xFE && u8[1] === 0xFF) return new TextDecoder("utf-16be").decode(u8.subarray(2));
  // UTF-16 without BOM: lots of zero bytes
  let z = 0; const n = Math.min(u8.length, 2000); for (let i = 1; i < n; i += 2) if (u8[i] === 0) z++;
  if (n > 20 && z > n / 4) return new TextDecoder("utf-16le").decode(u8);
  try { return new TextDecoder("utf-8", { fatal: true }).decode(u8); }
  catch (e) { try { return new TextDecoder("gb18030").decode(u8); } catch (e2) { return new TextDecoder("gbk").decode(u8); } }
};
BI.sniff = function (name, u8) {
  const n = String(name || "").toLowerCase();
  const h = Array.from(u8.subarray(0, 8)).map(b => b.toString(16).padStart(2, "0")).join("");
  if (h.startsWith("25504446")) return "pdf";                                  // %PDF
  if (h.startsWith("89504e47") || h.startsWith("ffd8ff") || h.startsWith("47494638") || h.startsWith("52494646")) return "image";
  if (/\.(heic|heif)$/.test(n) || h.slice(8, 16) === "66747970") return "image"; // ftyp (HEIC)
  if (h.startsWith("504b0304") || h.startsWith("d0cf11e0")) return "sheet";    // xlsx zip / old xls
  if (/\.(xlsx|xls|et)$/.test(n)) return "sheet";
  if (/\.(png|jpe?g|webp|gif)$/.test(n)) return "image";
  if (/\.pdf$/.test(n)) return "pdf";
  // some banks save HTML tables with an .xls name
  return "text";
};

/* ---------- CSV ---------- */
BI.parseCSV = function (text) {
  text = text.replace(/\r\n?/g, "\n");
  const first = text.split("\n").slice(0, 40);
  const score = d => first.reduce((a, l) => a + (l.split(d).length - 1), 0);
  const delim = [",", "\t", ";", "|"].sort((a, b) => score(b) - score(a))[0];
  const rows = []; let row = [], cell = "", q = false;
  for (let i = 0; i < text.length; i++) {
    const c = text[i];
    if (q) { if (c === '"') { if (text[i + 1] === '"') { cell += '"'; i++; } else q = false; } else cell += c; continue; }
    if (c === '"' && cell.trim() === "") { q = true; cell = ""; continue; }
    if (c === delim) { row.push(cell); cell = ""; continue; }
    if (c === "\n") { row.push(cell); rows.push(row); row = []; cell = ""; continue; }
    cell += c;
  }
  if (cell !== "" || row.length) { row.push(cell); rows.push(row); }
  return rows.map(r => r.map(c => String(c).replace(/^[\s\t=]+|[\s\t]+$/g, "").replace(/^"(.*)"$/, "$1")));
};
/* an HTML table saved as .xls */
BI.parseHTMLTable = function (text) {
  if (!/<table/i.test(text)) return null;
  const rows = [];
  text.replace(/<tr[\s\S]*?<\/tr>/gi, tr => {
    const r = []; tr.replace(/<t[dh][^>]*>([\s\S]*?)<\/t[dh]>/gi, (m, c) => { r.push(c.replace(/<[^>]+>/g, "").replace(/&nbsp;/g, " ").replace(/&amp;/g, "&").trim()); return m; });
    rows.push(r); return tr;
  });
  return rows.length ? rows : null;
};

/* ---------- values ---------- */
BI.toDate = function (v, opts) {
  if (v == null || v === "") return null;
  if (v instanceof Date && !isNaN(v)) return ymd(v.getFullYear(), v.getMonth() + 1, v.getDate());
  if (typeof v === "number") {
    if (v > 19900000 && v < 21001232) return ymd(Math.floor(v / 1e4), Math.floor(v / 100) % 100, v % 100);
    if (v > 25000 && v < 80000) { const d = new Date(Math.round((v - 25569) * 864e5)); return ymd(d.getUTCFullYear(), d.getUTCMonth() + 1, d.getUTCDate()); }
    return null;
  }
  let s = BI.simp(String(v)).trim(); let m;
  if ((m = s.match(/(19\d{2}|20\d{2})\s*[年\-/.]\s*(\d{1,2})\s*[月\-/.]\s*(\d{1,2})/))) return ymd(+m[1], +m[2], +m[3]);
  if ((m = s.match(/(?<!\d)(20\d{2})(\d{2})(\d{2})(?!\d)/))) return ymd(+m[1], +m[2], +m[3]);
  if ((m = s.match(/(?<!\d)(\d{1,2})[\/\-.](\d{1,2})[\/\-.](20\d{2}|\d{2})(?!\d)/))) {
    let y = +m[3]; if (y < 100) y += 2000;
    const a = +m[1], b = +m[2];
    if (a > 12) return ymd(y, b, a);
    if (b > 12) return ymd(y, a, b);
    return (opts && opts.mdy) ? ymd(y, a, b) : ymd(y, b, a);   // day first unless told otherwise
  }
  const MON = { jan: 1, feb: 2, mar: 3, apr: 4, may: 5, jun: 6, jul: 7, aug: 8, sep: 9, oct: 10, nov: 11, dec: 12 };
  if ((m = s.match(/(?<!\d)(\d{1,2})[\s\-]*(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*[\s\-,]*(20\d{2})/i))) return ymd(+m[3], MON[m[2].toLowerCase()], +m[1]);
  if ((m = s.match(/(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\.?\s+(\d{1,2}),?\s+(20\d{2})/i))) return ymd(+m[3], MON[m[1].toLowerCase()], +m[2]);
  if (opts && opts.year && (m = s.match(/(?<![\d.])(\d{1,2})\s*[月\-/.]\s*(\d{1,2})日?(?![\d.]|\s*[\-/.]\s*\d)/))) return ymd(opts.year, +m[1], +m[2]);
  return null;
};
/* "¥1,234.50" -> 1234.5 ; "(12.00)" -> -12 ; "12.00-" -> -12 ; "30.00 CR" -> {v:30, cr:true} */
BI.toNum = function (v) {
  if (typeof v === "number") return v;
  let s = BI.simp(String(v == null ? "" : v)).trim();
  if (!s) return NaN;
  let neg = false, cr = null;
  if (/\bcr\b|贷$/i.test(s)) cr = true; else if (/\bdr\b|借$/i.test(s)) cr = false;
  s = s.replace(/\b(cr|dr)\b|[借贷]$/ig, "").replace(/[¥￥$€£元]|rmb|cny|myr|rm|hkd|usd|sgd|nt|hk|s\$/ig, "").replace(/[,，\s]/g, "").replace(/[−－—–]/g, "-");
  if (/^\(.*\)$/.test(s)) { neg = true; s = s.slice(1, -1); }
  if (/^-/.test(s)) { neg = !neg; s = s.slice(1); } else if (/^\+/.test(s)) s = s.slice(1);
  if (/-$/.test(s)) { neg = !neg; s = s.slice(0, -1); }
  if (!/^\d+(\.\d+)?$/.test(s)) return NaN;
  const n = parseFloat(s) * (neg ? -1 : 1);
  if (cr !== null) { const o = new Number(n); o.cr = cr; return o; }
  return n;
};

/* ---------- table header detection ---------- */
const K = {
  date: ["交易日期", "交易时间", "记账日期", "记账日", "入账日期", "交易日", "日期", "时间", "账单日期", "发生日期", "transactiondate", "transdate", "postingdate", "postdate", "valuedate", "date"],
  amt: ["交易金额", "发生额", "金额(元)", "金额", "交易额", "记账金额", "人民币金额", "amount", "amt", "transactionamount"],
  inc: ["收入金额", "收入", "存入金额", "存入", "贷方金额", "贷方发生额", "贷方", "credit", "deposit", "moneyin", "paidin"],
  exp: ["支出金额", "支出", "取出金额", "支取", "借方金额", "借方发生额", "借方", "debit", "withdrawal", "moneyout", "paidout"],
  dir: ["收/支", "收支类型", "收支", "借贷标志", "借贷方向", "借贷", "收付标志", "交易方向", "资金流向", "dr/cr", "crdr", "type"],
  desc: ["交易摘要", "摘要", "商品说明", "商品名称", "商品", "交易说明", "交易描述", "附言", "用途", "交易用途", "交易类型", "交易分类", "业务类型", "交易地点", "备注", "description", "details", "particulars", "narrative", "transactiondescription", "remarks", "remark", "reference"],
  party: ["交易对方", "对方户名", "对方名称", "对方账户名", "收/付款人", "对手方", "商户名称", "商户", "payee", "merchant"],
  status: ["交易状态", "当前状态", "状态"],
  bal: ["余额", "账户余额", "balance"],
};
const isKey = (cell, list, exact) => { const c = BI.norm(cell); if (!c || c.length > 16) return -1; for (let i = 0; i < list.length; i++) { const k = list[i]; if (c === k || (!exact && c.includes(k))) return i; } return -1; };
BI.findHeader = function (rows) {
  let best = null;
  for (let r = 0; r < Math.min(rows.length, 60); r++) {
    const row = rows[r] || []; const cols = {};
    const take = (key, i, rank) => { if (cols[key] == null || rank < cols[key].rank) cols[key] = { i, rank }; };
    row.forEach((cell, i) => {
      const c = BI.norm(cell); if (!c) return;
      if (/余额|balance/.test(c)) { take("bal", i, 0); return; }
      let k;
      if ((k = isKey(c, K.dir, true)) >= 0) take("dir", i, k);
      else if ((k = isKey(c, K.inc)) >= 0 && !/方式|账户|账号/.test(c)) take("inc", i, k);
      else if ((k = isKey(c, K.exp)) >= 0 && !/方式|账户|账号/.test(c)) take("exp", i, k);
      else if ((k = isKey(c, K.amt)) >= 0) take("amt", i, k);
      else if ((k = isKey(c, K.date)) >= 0) take("date", i, k);
      else if ((k = isKey(c, K.status)) >= 0) take("status", i, k);
      else if ((k = isKey(c, K.party)) >= 0) take("party", i, k);
      else if ((k = isKey(c, K.desc)) >= 0) take("desc", i, k);
    });
    const score = (cols.date ? 2 : 0) + (cols.amt || cols.inc || cols.exp ? 2 : 0) + (cols.desc ? 1 : 0) + (cols.dir ? 1 : 0) + (cols.party ? 1 : 0);
    if (cols.date && (cols.amt || cols.inc || cols.exp) && (!best || score > best.score)) {
      const o = {}; Object.keys(cols).forEach(k => o[k] = cols[k].i);
      best = { idx: r, cols: o, score };
    }
  }
  return best;
};

const INCOME_WORDS = /收入|存入|转入|入账|工资|代发|薪|奖金|利息|结息|退款|退货|返现|红包.*来自|收款|还款成功|interest|salary|refund|deposit|credit/i;
BI.tableToRows = function (rows, opts) {
  opts = opts || {};
  const h = BI.findHeader(rows);
  if (!h) return null;
  const C = h.cols, out = []; let skipped = 0;
  const yearHint = (() => { for (const r of rows.slice(h.idx + 1, h.idx + 40)) { const d = BI.toDate(r[C.date]); if (d) return +d.slice(0, 4); } return new Date().getFullYear(); })();
  for (let r = h.idx + 1; r < rows.length; r++) {
    const row = rows[r] || [];
    const date = BI.toDate(row[C.date], { year: yearHint });
    if (!date) { if (row.some(c => String(c).trim())) skipped++; continue; }
    const st = C.status != null ? BI.simp(row[C.status]) : "";
    if (/关闭|失败|撤销|已冲正|冲正|未成功|已取消/.test(st)) { skipped++; continue; }
    let amt = NaN, kind = null;
    if (C.inc != null || C.exp != null) {
      const i = C.inc != null ? BI.toNum(row[C.inc]) : NaN, e = C.exp != null ? BI.toNum(row[C.exp]) : NaN;
      if (i && Math.abs(i) > 0) { amt = Math.abs(i); kind = +i < 0 ? "expense" : "income"; }
      else if (e && Math.abs(e) > 0) { amt = Math.abs(e); kind = +e < 0 ? "income" : "expense"; }
    }
    if (isNaN(amt) && C.amt != null) {
      const v = BI.toNum(row[C.amt]);
      if (!isNaN(v) && +v !== 0) {
        amt = Math.abs(v);
        const d = C.dir != null ? BI.simp(row[C.dir]) : "";
        if (/不计|中性|^\/$|^-$/.test(d.trim())) { skipped++; continue; }
        if (/支|出|借|付|debit|^dr$|^d$/i.test(d)) kind = "expense";
        else if (/收|入|贷|credit|^cr$|^c$/i.test(d)) kind = "income";
        else if (v.cr === true) kind = "income";
        else if (v.cr === false) kind = "expense";
        else kind = +v < 0 ? (opts.positiveIsExpense ? "income" : "expense") : (opts.positiveIsExpense ? "expense" : "signless");
      }
    }
    if (!(amt > 0)) { skipped++; continue; }
    const parts = [];
    [C.party, C.desc].forEach(ci => { if (ci != null) { const t = String(row[ci] || "").trim(); if (t && t !== "/" && !parts.includes(t)) parts.push(t); } });
    let desc = parts.join(" · ").replace(/\s+/g, " ").slice(0, 60);
    if (kind === "signless") kind = INCOME_WORDS.test(desc) ? "income" : "expense";
    out.push({ date, amt: Math.round(amt * 100) / 100, kind, desc });
  }
  return { rows: out, skipped, header: h };
};

/* ---------- PDF text / OCR lines in a table layout ----------
   items: [{t, x, y, w}] with y growing downwards. */
BI.groupLines = function (items, tol) {
  const it = items.filter(o => String(o.t).trim()).slice().sort((a, b) => a.y - b.y || a.x - b.x);
  const lines = [];
  for (const o of it) {
    const l = lines.length && lines[lines.length - 1];
    if (l && Math.abs(l.y - o.y) <= (tol || Math.max(3, (o.h || 10) * .45))) l.cells.push(o);
    else lines.push({ y: o.y, cells: [o] });
  }
  lines.forEach(l => { l.cells.sort((a, b) => a.x - b.x); l.text = l.cells.map(c => c.t).join(" "); });
  return lines;
};
const MONEY = /^[+\-−－]?\s*(?:[¥￥$]|RM|HK\$|S\$)?\s*[+\-−－]?\d{1,3}(?:[,，]\d{3})*(?:\.\d{1,2})$|^[+\-−－]?\s*(?:[¥￥$]|RM)?\s*\d+\.\d{2}(?:\s*(?:CR|DR))?$/i;
BI.linesToRows = function (lines, opts) {
  opts = opts || {};
  // split cells that hold several values ("2026-12-01 美团 -36.00")
  const cellsOf = l => {
    const out = [];
    l.cells.forEach(c => {
      const parts = String(c.t).trim().split(/\s{1,}/);
      if (parts.length === 1) { out.push(c); return; }
      const step = (c.w || parts.join(" ").length * 6) / Math.max(1, String(c.t).length);
      let off = 0; parts.forEach(p => { const i = String(c.t).indexOf(p, off); out.push({ t: p, x: c.x + Math.max(0, i) * step, w: p.length * step }); off = i + p.length; });
    });
    return out;
  };
  let header = null, year = opts.year || null;
  const all = lines.map(cellsOf);
  const text = lines.map(l => l.text).join("\n");
  let m = BI.simp(text).match(/(20\d{2})\s*[年\-/.]\s*\d{1,2}/); if (m && !year) year = +m[1];
  if (!year) year = new Date().getFullYear();
  const hasBal = /余额|餘額|balance/i.test(text);
  const out = [];
  for (let li = 0; li < all.length; li++) {
    const cells = all[li];
    // header row: remember column positions
    const roles = cells.map(c => { const n = BI.norm(c.t);
      if (/余额|balance/.test(n)) return "bal";
      if (isKey(n, K.inc) >= 0 && n.length <= 8) return "inc";
      if (isKey(n, K.exp) >= 0 && n.length <= 8) return "exp";
      if (isKey(n, K.amt) >= 0 && n.length <= 8) return "amt";
      if (isKey(n, K.date) >= 0 && n.length <= 8) return "date";
      return null; });
    if (roles.filter(Boolean).length >= 2 && roles.includes("date")) {
      header = cells.map((c, i) => ({ role: roles[i], x: c.x + (c.w || 0) / 2 })).filter(o => o.role);
      continue;
    }
    // a transaction row starts with (or contains early) a date
    let di = -1, date = null;
    for (let i = 0; i < Math.min(cells.length, 3); i++) { const d = BI.toDate(cells[i].t, { year }); if (d) { di = i; date = d; break; } }
    if (!date) continue;
    const money = [];
    cells.forEach((c, i) => { if (i !== di && MONEY.test(String(c.t).trim())) { const v = BI.toNum(c.t); if (!isNaN(v)) money.push({ v, c, i }); } });
    if (!money.length) continue;
    let pick = null, kind = null;
    if (header) {
      const near = c => { const cx = c.x + (c.w || 0) / 2; let b = null; header.forEach(h => { const d = Math.abs(h.x - cx); if (!b || d < b.d) b = { d, role: h.role }; }); return b && b.role; };
      for (const mo of money) { const r = near(mo.c); if (r === "bal" || r === "date") continue; if (+mo.v === 0) continue;
        if (r === "inc") { pick = mo; kind = +mo.v < 0 ? "expense" : "income"; break; }
        if (r === "exp") { pick = mo; kind = +mo.v < 0 ? "income" : "expense"; break; }
        pick = mo; break; }
    }
    if (!pick) { const cand = money.filter(x => +x.v !== 0); if (!cand.length) continue; pick = (hasBal && cand.length >= 2) ? cand[0] : cand[0]; }
    const v = pick.v;
    if (!kind) {
      if (v.cr === true) kind = "income"; else if (v.cr === false) kind = "expense";
      else if (+v < 0) kind = opts.positiveIsExpense ? "income" : "expense";
      else if (/^\+/.test(String(pick.c.t).trim())) kind = "income";
      else kind = opts.positiveIsExpense ? "expense" : "signless";
    }
    const desc = cells.filter((c, i) => i !== di && !money.some(mo => mo.i === i) && !BI.toDate(c.t, { year }) && !/^\d{1,2}:\d{2}(:\d{2})?$/.test(c.t) && !/^[\d*]{4,}$/.test(c.t) && !/^(cny|rmb|人民币|myr)$/i.test(c.t))
      .map(c => c.t).join(" ").replace(/\s+/g, " ").trim().slice(0, 60);
    if (kind === "signless") kind = INCOME_WORDS.test(desc) ? "income" : "expense";
    out.push({ date, amt: Math.round(Math.abs(+v) * 100) / 100, kind, desc });
  }
  return out;
};

/* ---------- screenshot of a payment / bank app list ----------
   lines: [{t,x,y,w,h}] in image pixels. Based on the bill reader in 订阅卡包, keeps income too. */
BI.parseShot = function (lines, todayStr, imgH) {
  const CJK = "\\u4e00-\\u9fff";
  const norm = t => BI.simp(String(t || ""))
    .replace(/[ 　]/g, " ")
    .replace(new RegExp(`(?<=[${CJK}])\\s+(?=[${CJK}])`, "g"), "")
    .replace(/(?<=\d)\s*([.．,，:：])\s*(?=\d)/g, "$1")
    .replace(/([+\-−－—–])\s+(?=[\d¥￥$R])/g, "$1")
    .replace(/([¥￥$])\s+(?=\d)/g, "$1")
    .replace(/\s+/g, " ").trim();
  const [ty, tm, td] = todayStr.split("-").map(Number); const T = new Date(ty, tm - 1, td);
  const fmt = d => d.getFullYear() + "-" + p2(d.getMonth() + 1) + "-" + p2(d.getDate());
  const mkDay = (y, m, d) => { if (!(m >= 1 && m <= 12 && d >= 1 && d <= 31)) return null; let dt = new Date(y || T.getFullYear(), m - 1, d);
    if (dt.getMonth() !== m - 1) return null; if (!y && dt - T > 2 * 864e5) dt = new Date(T.getFullYear() - 1, m - 1, d); return fmt(dt); };
  function parseDate(s) {
    let m;
    if ((m = s.match(/(20\d{2})\s*[年\-/.]\s*(\d{1,2})\s*[月\-/.]\s*(\d{1,2})/))) { const v = mkDay(+m[1], +m[2], +m[3]); if (v) return { d: v, k: "day" }; }
    if ((m = s.match(/(?<!\d)(\d{1,2})\s*月\s*(\d{1,2})\s*日/))) { const v = mkDay(0, +m[1], +m[2]); if (v) return { d: v, k: "day" }; }
    if (/今天/.test(s)) return { d: todayStr, k: "day" };
    if (/昨天/.test(s)) { const d = new Date(T); d.setDate(d.getDate() - 1); return { d: fmt(d), k: "day" }; }
    if (/前天/.test(s)) { const d = new Date(T); d.setDate(d.getDate() - 2); return { d: fmt(d), k: "day" }; }
    if ((m = s.match(/(?<!\d)(\d{1,2})\/(\d{1,2})\/(20\d{2})/))) { const v = mkDay(+m[3], +m[2], +m[1]) || mkDay(+m[3], +m[1], +m[2]); if (v) return { d: v, k: "day" }; }
    if ((m = s.match(/(?<![\d.:])(\d{1,2})[-/](\d{1,2})(?![\d.]|\s*[-/]\d)/))) { const v = +m[1] > 12 ? mkDay(0, +m[2], +m[1]) : mkDay(0, +m[1], +m[2]); if (v) return { d: v, k: "day" }; }
    if ((m = s.match(/(20\d{2})\s*年\s*(\d{1,2})\s*月(?!\s*\d)/))) { if (+m[2] >= 1 && +m[2] <= 12) return { d: m[1] + "-" + p2(+m[2]) + "-01", k: "month" }; }
    return null;
  }
  const AMT = /(^|[^\d.,，:：/\-])([+\-−－—–])?\s*(¥|￥|RM|MYR|S\$|HK\$|US\$|\$|CNY)?\s*([+\-−－—–])?\s*(\d{1,3}(?:[,，]\d{3})+|\d+)(?:[.．](\d{2}))?\s*(元)?(?=$|\s|[)）])/g;
  function amounts(t) { const out = []; let m; AMT.lastIndex = 0;
    while ((m = AMT.exec(t))) { const sign = m[2] || m[4] || "", cur = m[3] || m[7] || "", dec = m[6];
      if (dec === undefined && !cur) continue;
      const num = parseFloat(m[5].replace(/[,，]/g, "") + "." + (dec || "0")); if (!(num >= 0) || num > 1e8) continue;
      out.push({ v: num, sign: /[+]/.test(sign) ? "+" : sign ? "-" : "", start: m.index + m[1].length, end: AMT.lastIndex }); }
    return out; }
  const STATUS = /^(交易成功|支付成功|付款成功|已支付|已完成|成功|对方已收钱|已收钱|已存入零钱|待支付|账单详情|全部账单|账单|筛选|查找交易|收支统计|统计|支出|收入|本月|全部|更多|详情|零钱|余额|明细|交易明细|收支明细)$/;
  const SUMMARY = /支出|收入|合计|总计|共计|余额|预算|已支出|本月|累计|可用|额度|笔数|日均|月均|平均|最多|最高|统计|Total|Balance|Spent|Income/i;
  const INC = /退款|退还|已退|返现|收款|转入|来自|入账|收入|工资|代发|利息|存入/;
  const cleanTitle = t => t.replace(/^[A-Za-z]{1,3}\s*[|｜]\s*/, "").replace(new RegExp(`^[^${CJK}A-Za-z0-9]+`), "").replace(/[|｜]+$/, "")
    .replace(/\s*(交易成功|支付成功|已支付|已完成)$/, "").trim();
  const meaningful = t => new RegExp(`[${CJK}A-Za-z]{2,}|[${CJK}]`).test(t) && !STATUS.test(t);
  let L = lines.map((l, i) => ({ i, t: norm(l.t), x: +l.x || 0, y: +l.y || 0, w: +l.w || 0, h: Math.max(1, +l.h || 1) }))
    .filter(l => l.t && !(imgH && l.y + l.h < imgH * .04));
  L.forEach(l => { l.cy = l.y + l.h / 2; l.am = amounts(l.t); l.dt = parseDate(l.t); });
  L.sort((a, b) => a.cy - b.cy || a.x - b.x);
  const hs = L.map(l => l.h).sort((a, b) => a - b); const medH = hs.length ? hs[Math.floor(hs.length / 2)] : 30;
  const items = []; let sectDay = null, sectMonth = null; const used = new Set();
  for (const l of L) {
    if (l.dt && SUMMARY.test(l.t) && l.am.length <= 2) { if (l.dt.k === "month") { sectMonth = l.dt.d; sectDay = null; } else sectDay = l.dt.d; continue; }
    if (!l.am.length) {
      if (l.dt && !L.some(o => o !== l && o.am.length && Math.abs(o.cy - l.cy) < medH * .7)) {
        if (l.dt.k === "month") { sectMonth = l.dt.d; sectDay = null; }
        else if (l.t.replace(/[\d\s年月日\-/.:：星期周一二三四五六日天今昨前]/g, "").length <= 2) sectDay = l.dt.d;
      }
      continue;
    }
    if (l.am.length > 1) continue;
    const a = l.am[0]; if (!(a.v > 0)) continue;
    const pre = cleanTitle(l.t.slice(0, a.start));
    if (SUMMARY.test(pre) && !/[-−－—–]/.test(a.sign)) continue;
    if (/^(支出|收入|合计|总计|共计|余额)/.test(pre)) continue;
    const tol = Math.max(l.h, medH) * .75;
    let title = meaningful(pre) ? pre : "", titleLine = null;
    if (!title) {
      const cands = L.filter(o => o !== l && !o.am.length && meaningful(o.t) && o.x < l.x && !used.has(o.i) && !(o.dt && o.t.replace(/[\d\s年月日:\-/.]/g, "").length < 2));
      titleLine = cands.filter(o => Math.abs(o.cy - l.cy) < tol).sort((p, q) => p.x - q.x)[0] ||
        cands.filter(o => o.cy < l.cy && l.cy - o.cy < medH * 2.2).sort((p, q) => q.cy - p.cy)[0] || null;
      if (!titleLine) { const above = L.filter(o => o !== l && o.cy < l.cy - tol * .5 && l.cy - o.cy < medH * 2.6).sort((p, q) => q.cy - p.cy)[0]; if (above && SUMMARY.test(above.t)) continue; }
      if (titleLine) { if (SUMMARY.test(titleLine.t) && a.sign !== "-") continue; title = cleanTitle(titleLine.t); used.add(titleLine.i); }
    }
    const anchorY = titleLine ? Math.min(titleLine.cy, l.cy) : l.cy;
    const nextAmt = L.filter(o => o.am.length && o.cy > l.cy + tol).reduce((m, o) => Math.min(m, o.cy), Infinity);
    const dl = L.filter(o => o.dt && o.dt.k === "day" && !o.am.length && o.cy >= anchorY - tol && o.cy - l.cy < medH * 3.2 && o.cy < nextAmt - tol)
      .sort((p, q) => Math.abs(p.cy - l.cy) - Math.abs(q.cy - l.cy))[0];
    let date = dl ? dl.dt.d : (l.dt && l.dt.k === "day" ? l.dt.d : sectDay);
    if (!date) date = sectMonth || todayStr;
    const near = L.filter(o => o !== l && Math.abs(o.cy - l.cy) < medH * 2 && o.cy >= anchorY - tol).map(o => o.t).join(" ");
    const income = a.sign === "+" || INC.test(title) || /已全额退款|退款成功|已退款/.test(near);
    items.push({ date, amt: a.v, kind: income ? "income" : "expense", desc: (title || "").slice(0, 60) });
  }
  return items;
};

/* ---------- category, card hints ---------- */
const CAT_RULES = [
  ["餐飲", /美团|饿了么|外卖|餐|饭|面馆|咖啡|瑞幸|星巴克|luckin|starbucks|奶茶|喜茶|蜜雪|茶百道|霸王茶姬|麦当劳|肯德基|KFC|McDonald|必胜客|汉堡|食品|烧烤|火锅|早餐|午餐|晚餐|夜宵|面包|甜品|蛋糕|GrabFood|foodpanda|restaurant|cafe/i],
  ["交通", /滴滴|打车|出租|地铁|公交|出行|高德|铁路|12306|高铁|火车|单车|哈啰|Grab(?!\s*Food)|Touch.?n.?Go|TNG|MRT|LRT|taxi|航空|机票/i],
  ["養車", /加油|石化|石油|中石化|中石油|壳牌|Shell|Petronas|洗车|保养|车险/i],
  ["停車", /停车|ETC|高速|toll|parking/i],
  ["購物", /淘宝|天猫|京东|拼多多|抖音|唯品会|闲鱼|商城|旗舰店|专卖|优衣库|Shopee|Lazada|Uniqlo|购物|服饰|鞋/i],
  ["日用", /超市|便利店|7-?Eleven|全家|罗森|盒马|永辉|沃尔玛|山姆|大润发|家乐福|百货|Aeon|Lotus|Watsons|屈臣氏/i],
  ["住房", /房租|租金|物业|水费|电费|燃气|天然气|宽带|网费|房贷/i],
  ["話費", /话费|移动|联通|电信|充值|流量/i],
  ["娛樂", /电影|影城|影院|猫眼|游戏|KTV|演出|门票|演唱会|Steam|Netflix|会员|视频|音乐/i],
  ["醫療", /医院|药|诊所|医疗|体检|牙科|clinic|pharmacy|hospital/i],
  ["教育", /书店|图书|课程|教育|学费|培训/i],
  ["旅行", /酒店|宾馆|携程|飞猪|去哪儿|同程|Agoda|Booking|Airbnb|Trip\.com|hotel|景区/i],
  ["人情", /红包|礼物|礼金|份子/i],
];
const ICAT_RULES = [["工資", /工资|代发|薪|salary|payroll/i], ["獎金", /奖金|年终|bonus/i], ["理財", /利息|结息|理财|基金|分红|收益|interest|dividend/i],
  ["退款", /退款|退货|返现|refund|cashback/i], ["紅包", /红包/i]];
BI.guessCat = function (desc, kind) {
  const s = BI.simp(desc || "");
  for (const [c, re] of (kind === "income" ? ICAT_RULES : CAT_RULES)) if (re.test(s)) return c;
  return "其他";
};
/* "尾号1234" / "卡号 6222****1234" -> "1234" */
BI.findLast4 = function (text) {
  const s = BI.simp(String(text || ""));
  const kw = /(?:尾号|末四位|后四位|卡号|账号|帐号|account(?:\s*no\.?)?|card(?:\s*no\.?)?)[^\d\n*]{0,8}/ig;
  let m;
  while ((m = kw.exec(s))) {
    const tail = s.slice(m.index + m[0].length, m.index + m[0].length + 32);
    let t = tail.match(/^[\d\s]{0,8}[*xX•·]{2,}[\s*xX•·]*(\d{4})(?!\d)/); if (t) return t[1];   // 6214 **** **** 8821
    t = tail.match(/^(\d{4})(?!\d)/); if (t && /尾号|末四位|后四位/.test(m[0])) return t[1];    // 尾号8821
    t = tail.match(/^(\d[\d ]{10,22}\d)/); if (t) { const d = t[1].replace(/ /g, ""); if (d.length >= 12 && d.length <= 19) return d.slice(-4); }
  }
  m = s.match(/\d{4,6}[*xX]{4,}(\d{4})(?!\d)/); if (m) return m[1];
  return null;
};
/* Should a statement's positive amounts count as spending? (credit card bills) */
BI.looksLikeCreditBill = text => /信用卡|账单金额|本期应还|最低还款|credit\s*card|statement\s*balance|minimum\s*payment/i.test(BI.simp(text || ""));

/* ---------- duplicate check ---------- */
BI.keyOf = (card, r) => card + "|" + r.date + "|" + (+r.amt).toFixed(2) + "|" + r.kind;
/* rows get .dup=true when an equal record (same card, day, amount, in/out) already exists.
   Two equal rows in one file stay separate entries; only as many as already exist are marked. */
BI.markDups = function (rows, existing, card) {
  const have = {};
  existing.forEach(r => { if (r.card !== card || r.kind === "transfer") return; const k = BI.keyOf(card, r); have[k] = (have[k] || 0) + 1; });
  rows.forEach(r => { const k = BI.keyOf(card, r); if (have[k] > 0) { r.dup = true; have[k]--; } else r.dup = false; });
  return rows;
};

root.BI = BI;
if (typeof module !== "undefined") module.exports = BI;
})(typeof window !== "undefined" ? window : globalThis);

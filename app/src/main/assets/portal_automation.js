/**
 * JBVNL Customer Portal Automation Script
 * Injected into Android WebView.
 *
 * Strategy:
 * 1. Hook fetch() and XMLHttpRequest to capture JSON API payloads for consumption pattern.
 * 2. Detect and fill login inputs (dispatches input/change events for Angular/SPA forms).
 * 3. Pause immediately if a CAPTCHA is detected (never attempts to bypass CAPTCHAs).
 * 4. Click Login -> Navigate to "Consumption Pattern" -> Extract graph/chart/table data.
 */
(function () {
  if (window.__jbvnlAutomationLoaded) {
    return;
  }
  window.__jbvnlAutomationLoaded = true;

  const bridge = window.JbvnlBridge;

  function log(message) {
    if (bridge && typeof bridge.onStatus === "function") {
      bridge.onStatus(String(message));
    }
    console.log("[JBVNL-Auto]", message);
  }

  function sendData(source, jsonPayload) {
    if (bridge && typeof bridge.onDataCaptured === "function") {
      bridge.onDataCaptured(source, typeof jsonPayload === "string" ? jsonPayload : JSON.stringify(jsonPayload));
    }
  }

  function notifyCaptcha() {
    if (bridge && typeof bridge.onCaptchaDetected === "function") {
      bridge.onCaptchaDetected();
    }
  }

  function notifyLoginSuccess() {
    if (bridge && typeof bridge.onLoginSuccess === "function") {
      bridge.onLoginSuccess();
    }
  }

  function sendProfile(obj) {
    if (bridge && typeof bridge.onProfileCaptured === "function") {
      bridge.onProfileCaptured(JSON.stringify(obj));
    }
  }

  function sendEstimate(obj) {
    if (bridge && typeof bridge.onEstimateCaptured === "function") {
      bridge.onEstimateCaptured(JSON.stringify(obj));
    }
  }

  function sendMonthlyBill(obj) {
    if (bridge && typeof bridge.onMonthlyBillCaptured === "function") {
      bridge.onMonthlyBillCaptured(JSON.stringify(obj));
    }
  }

  function sendTodaysDetails(obj) {
    if (bridge && typeof bridge.onTodaysDetailsCaptured === "function") {
      bridge.onTodaysDetailsCaptured(JSON.stringify(obj));
    }
  }

  // --- 1. Network Interceptor (captures JSON consumption API responses) ---
  const CONSUMPTION_URL_HINTS = [
    "consumptionpatterndata",
    "consumption",
    "usage",
    "pattern",
    "fluentgrid",
    "graph",
    "chart",
    "history",
    "meter",
    "unit"
  ];

  function maybeCaptureApiPayload(url, text) {
    if (!url || !text) return;
    const lowerUrl = String(url).toLowerCase();
    const isRelevant = CONSUMPTION_URL_HINTS.some((h) => lowerUrl.includes(h));
    if (!isRelevant) return;

    const trimmed = text.trim();
    if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return;

    try {
      const parsed = JSON.parse(trimmed);
      log("Captured API payload from: " + url);
      sendData("API", JSON.stringify({ url: url, data: parsed }));
    } catch (_) {
      // Not valid JSON
    }
  }

  const originalFetch = window.fetch;
  if (originalFetch) {
    window.fetch = async function (...args) {
      const response = await originalFetch.apply(this, args);
      try {
        const clone = response.clone();
        const url = (args[0] && args[0].url) ? args[0].url : String(args[0] || "");
        clone.text().then((text) => maybeCaptureApiPayload(url, text)).catch(() => {});
      } catch (_) {}
      return response;
    };
  }

  const origOpen = XMLHttpRequest.prototype.open;
  const origSend = XMLHttpRequest.prototype.send;
  XMLHttpRequest.prototype.open = function (method, url) {
    this.__jbvnlUrl = url;
    return origOpen.apply(this, arguments);
  };
  XMLHttpRequest.prototype.send = function () {
    this.addEventListener("load", function () {
      try {
        if (this.responseType === "" || this.responseType === "text") {
          maybeCaptureApiPayload(this.__jbvnlUrl, this.responseText);
        }
      } catch (_) {}
    });
    return origSend.apply(this, arguments);
  };

  // --- 2. DOM helpers (Angular / React safe input filling) ---
  function setNativeValue(element, value) {
    const prototype = Object.getPrototypeOf(element);
    const descriptor = Object.getOwnPropertyDescriptor(prototype, "value") ||
      Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value");
    if (descriptor && descriptor.set) {
      descriptor.set.call(element, value);
    } else {
      element.value = value;
    }
    element.dispatchEvent(new Event("input", { bubbles: true }));
    element.dispatchEvent(new Event("change", { bubbles: true }));
    element.dispatchEvent(new Event("blur", { bubbles: true }));
  }

  function hasCaptcha() {
    const selectors = [
      'iframe[src*="recaptcha"]',
      'iframe[src*="hcaptcha"]',
      'iframe[src*="turnstile"]',
      '.g-recaptcha',
      'input[name*="captcha" i]',
      'input[placeholder*="captcha" i]',
      'img[src*="captcha" i]'
    ];
    return selectors.some((sel) => {
      const el = document.querySelector(sel);
      return el && el.offsetParent !== null;
    });
  }

  function findAccountInput() {
    const candidates = [
      'input[formcontrolname="customerNo"]',
      'input[data-placeholder*="Account/SC Number" i]',
      'input[formcontrolname*="customer" i]',
      'input[formcontrolname*="account" i]',
      'input[formcontrolname*="consumer" i]',
      'input[formcontrolname*="user" i]',
      'input[data-placeholder*="account" i]',
      'input[name*="account" i]',
      'input[name*="consumer" i]',
      'input[name*="user" i]',
      'input[id*="account" i]',
      'input[id*="consumer" i]',
      'input[placeholder*="account" i]',
      'input[placeholder*="consumer" i]',
      'input[placeholder*="ca number" i]',
      '#mat-input-0',
      'input[type="text"]',
      'input[type="number"]',
      'input[type="tel"]'
    ];
    for (const sel of candidates) {
      const list = document.querySelectorAll(sel);
      for (const el of list) {
        if (el.offsetParent !== null && !el.disabled && el.type !== "password") {
          return el;
        }
      }
    }
    return null;
  }

  function findPasswordInput() {
    const candidates = [
      'input[formcontrolname="password"]',
      '#mat-input-1',
      'input[type="password"]'
    ];
    for (const sel of candidates) {
      const list = document.querySelectorAll(sel);
      for (const el of list) {
        if (el.offsetParent !== null && !el.disabled) {
          return el;
        }
      }
    }
    return null;
  }

  function ensurePasswordRadioSelected() {
    const radios = Array.from(document.querySelectorAll('mat-radio-button, label'));
    const pwdRadio = radios.find((el) => {
      if (el.offsetParent === null) return false;
      const txt = (el.innerText || "").trim().toLowerCase();
      return txt === "password";
    });
    if (pwdRadio) {
      const input = pwdRadio.querySelector('input[type="radio"]') || pwdRadio;
      if (!input.checked && !pwdRadio.classList.contains("mat-radio-checked")) {
        pwdRadio.click();
      }
    }
  }

  function findLoginButton() {
    // Exact JBVNL Customer Portal button: <button class="btn btn-success btn-sm">Lets Go</button>
    const buttons = Array.from(document.querySelectorAll('button, input[type="submit"], a[role="button"]'));
    const exactMatch = buttons.find((btn) => {
      if (btn.offsetParent === null || btn.disabled) return false;
      const text = (btn.innerText || btn.value || "").trim().toLowerCase();
      return text === "lets go" || text === "let's go" || text === "login" || text === "log in" || text === "sign in";
    });
    if (exactMatch) return exactMatch;

    const btnSuccess = document.querySelector("button.btn.btn-success");
    if (btnSuccess && btnSuccess.offsetParent !== null && !btnSuccess.disabled) {
      return btnSuccess;
    }

    const fuzzyMatch = buttons.find((btn) => {
      if (btn.offsetParent === null || btn.disabled) return false;
      const text = (btn.innerText || btn.value || "").trim().toLowerCase();
      return text.includes("lets go") || text.includes("let's go") || text.includes("login");
    });
    return fuzzyMatch || null;
  }

  function isOnLoginPage() {
    const hash = (window.location.hash || "").toLowerCase();
    return hash.includes("login") || !!findPasswordInput();
  }

  // --- 3. Public Automation API called from Kotlin ---
  window.jbvnlRunLogin = function (accountNumber, password) {
    if (hasCaptcha()) {
      log("CAPTCHA detected on page. Please complete it manually.");
      notifyCaptcha();
      return false;
    }

    ensurePasswordRadioSelected();

    const accInput = findAccountInput();
    const pwdInput = findPasswordInput();
    if (!accInput || !pwdInput) {
      log("Waiting for login form fields...");
      return false;
    }

    log("Filling Account/SC Number and password...");
    setNativeValue(accInput, accountNumber);
    setNativeValue(pwdInput, password);

    const loginBtn = findLoginButton();
    if (loginBtn) {
      setTimeout(() => {
        if (hasCaptcha()) {
          notifyCaptcha();
          return;
        }
        log("Clicking 'Lets Go' button...");
        loginBtn.click();
      }, 450);
      return true;
    } else {
      log("'Lets Go' button not found yet. Please tap it manually if needed.");
      return false;
    }
  };

  function clickRadioByText(matcherFn) {
    const radios = Array.from(document.querySelectorAll("mat-radio-button"));
    const match = radios.find((el) => {
      if (el.offsetParent === null) return false;
      const txt = (el.innerText || "").trim().toLowerCase();
      return matcherFn(txt);
    });
    if (match) {
      const label = match.querySelector("label") || match;
      if (!match.classList.contains("mat-radio-checked")) {
        label.click();
      }
      return true;
    }
    return false;
  }

  window.jbvnlNavigateToConsumption = function () {
    if (isOnLoginPage()) {
      return false;
    }
    notifyLoginSuccess();

    const hash = (window.location.hash || "").toLowerCase();
    if (hash.includes("conspattern")) {
      log("Already on Consumption Pattern page (#/consPattern).");
      return true;
    }

    // Exact JBVNL Customer Portal link: <a href="#/consPattern">
    const exactLink = document.querySelector('a[href="#/consPattern"], a[href*="consPattern"]');
    if (exactLink && exactLink.offsetParent !== null) {
      log("Opening Consumption Pattern (#/consPattern)...");
      exactLink.click();
      return true;
    }

    // Fallback: direct hash navigation
    try {
      log("Navigating directly to #/consPattern...");
      window.location.hash = "#/consPattern";
      return true;
    } catch (_) {}

    const keywords = ["consumption pattern", "view consumption pattern", "consumption"];
    const clickables = Array.from(document.querySelectorAll("a, button, li, div[role='menuitem'], span"));
    for (const kw of keywords) {
      const target = clickables.find((el) => {
        if (el.offsetParent === null) return false;
        const txt = (el.innerText || "").trim().toLowerCase();
        return txt === kw || (txt.length < 40 && txt.includes(kw));
      });
      if (target) {
        log("Opening '" + (target.innerText || kw).trim() + "'...");
        target.click();
        return true;
      }
    }

    log("Could not find 'Consumption Pattern' link yet. You can also tap it manually.");
    return false;
  };

  window.jbvnlSelect30DaysGraph = function () {
    // Select KWH unit, 30 Days period, and Bar Chart view so the full 30-day graph renders
    clickRadioByText((t) => t === "kwh");
    const periodOk = clickRadioByText((t) => t.includes("30 days") || t === "30");
    clickRadioByText((t) => t.includes("bar_chart"));
    if (periodOk) {
      log("Selected 30 Days • KWH • Graph View...");
    }
    return periodOk;
  };

  window.jbvnlCaptureGraphImage = function () {
    try {
      const canvas = document.querySelector(
        "div[echarts][_echarts_instance_] canvas, div[_echarts_instance_] canvas, .chart-style canvas"
      );
      if (!canvas || canvas.width === 0 || canvas.height === 0) {
        log("Graph canvas not ready yet.");
        return false;
      }

      // Draw onto an offscreen white-background canvas so PNG isn't transparent
      const out = document.createElement("canvas");
      out.width = canvas.width;
      out.height = canvas.height;
      const ctx = out.getContext("2d");
      ctx.fillStyle = "#FFFFFF";
      ctx.fillRect(0, 0, out.width, out.height);
      ctx.drawImage(canvas, 0, 0);

      const dataUrl = out.toDataURL("image/png");
      if (dataUrl && dataUrl.length > 200 && bridge && typeof bridge.onGraphImageCaptured === "function") {
        bridge.onGraphImageCaptured(dataUrl);
        log("Captured 30-day graph snapshot PNG!");
        return true;
      }
    } catch (e) {
      log("Graph capture error: " + (e && e.message ? e.message : e));
    }
    return false;
  };

  window.jbvnlSelect30DaysAndTable = function () {
    // Select KWH unit and 30 Days period so we capture full daily history
    clickRadioByText((t) => t === "kwh");
    clickRadioByText((t) => t.includes("30 days") || t === "30");
    // Switch to Table View (mat-radio-button with icon "table_chart") for exact DOM rows
    const switched = clickRadioByText((t) => t.includes("table_chart") || t.includes("table"));
    if (switched) {
      log("Switched to Table View (30 Days, KWH)...");
    }
    return switched;
  };

  function readCurrentMatTableRows(targetMap) {
    let added = 0;
    const matRows = document.querySelectorAll("table.mat-table tbody tr, table.cdk-table tbody tr");
    matRows.forEach((tr) => {
      const dateCell = tr.querySelector("td.mat-column-lpDate, td.cdk-column-lpDate");
      const valCell = tr.querySelector("td.mat-column-kWImp, td.cdk-column-kWImp");
      if (dateCell && valCell) {
        const label = (dateCell.innerText || "").trim();
        const cleaned = (valCell.innerText || "").replace(/,/g, "").match(/-?\d+(\.\d+)?/);
        if (label && cleaned) {
          const val = parseFloat(cleaned[0]);
          if (!isNaN(val)) {
            if (!targetMap.has(label)) added++;
            targetMap.set(label, { label: label, value: val, series: "kWh" });
          }
        }
      }
    });
    return added;
  }

  function clickMatPaginatorButton(selector) {
    const btn = document.querySelector(selector);
    if (btn && !btn.disabled && btn.getAttribute("aria-disabled") !== "true") {
      btn.click();
      return true;
    }
    return false;
  }

  window.jbvnlExtractGraphData = function () {
    // Strategy A: Exact JBVNL Angular Material Table — read ALL paginator pages
    try {
      const hasMatTable = document.querySelector("table.mat-table tbody tr, table.cdk-table tbody tr");
      if (hasMatTable) {
        const rowMap = new Map();
        const hasPaginator = !!document.querySelector("mat-paginator");

        if (!hasPaginator) {
          readCurrentMatTableRows(rowMap);
          if (rowMap.size > 0) {
            const arr = Array.from(rowMap.values());
            log("Extracted " + arr.length + " consumption data point(s) from #/consPattern table.");
            sendData("CHART", JSON.stringify(arr));
            return arr.length;
          }
        } else {
          // Walk back to first page if possible, then collect every page sequentially
          clickMatPaginatorButton("button.mat-paginator-navigation-first");
          let pagesWalked = 0;

          const collectStep = function () {
            readCurrentMatTableRows(rowMap);
            pagesWalked++;
            const movedNext = pagesWalked < 12 &&
              clickMatPaginatorButton("button.mat-paginator-navigation-next");
            if (movedNext) {
              setTimeout(collectStep, 350);
            } else {
              const arr = Array.from(rowMap.values());
              if (arr.length > 0) {
                log("Extracted " + arr.length + " consumption day(s) across " + pagesWalked + " page(s)!");
                sendData("CHART", JSON.stringify(arr));
              }
            }
          };

          setTimeout(collectStep, 250);
          return 1;
        }
      }
    } catch (_) {}

    const extracted = [];

    // Strategy B: Apache ECharts instance (ngx-echarts div[echarts][_echarts_instance_])
    if (extracted.length === 0) {
      try {
        const chartEl = document.querySelector("div[echarts][_echarts_instance_], div[_echarts_instance_]");
        if (chartEl && window.echarts && typeof window.echarts.getInstanceByDom === "function") {
          const instance = window.echarts.getInstanceByDom(chartEl);
          const opt = instance && instance.getOption ? instance.getOption() : null;
          if (opt && opt.xAxis && opt.series && opt.series.length > 0) {
            const xData = (opt.xAxis[0] && opt.xAxis[0].data) ? opt.xAxis[0].data : [];
            const series = opt.series[0];
            const sData = series.data || [];
            sData.forEach((rawPt, idx) => {
              const label = xData[idx] || String(idx + 1);
              const val = (typeof rawPt === "object" && rawPt !== null)
                ? parseFloat(rawPt.value)
                : parseFloat(rawPt);
              if (!isNaN(val)) {
                extracted.push({ label: String(label), value: val, series: series.name || "ECharts" });
              }
            });
          }
        }
      } catch (_) {}
    }

    // Strategy C: Generic HTML Table fallback
    if (extracted.length === 0) {
      try {
        const rows = document.querySelectorAll("table tbody tr");
        rows.forEach((tr) => {
          const cells = Array.from(tr.querySelectorAll("td")).map((td) => (td.innerText || "").trim());
          if (cells.length >= 2) {
            const label = cells[0];
            for (let i = 1; i < cells.length; i++) {
              const cleaned = cells[i].replace(/,/g, "").match(/-?\d+(\.\d+)?/);
              if (cleaned) {
                const val = parseFloat(cleaned[0]);
                if (!isNaN(val) && label.length > 0) {
                  extracted.push({ label: label, value: val, series: "Table" });
                  break;
                }
              }
            }
          }
        });
      } catch (_) {}
    }

    if (extracted.length > 0) {
      log("Extracted " + extracted.length + " consumption data point(s) from #/consPattern.");
      sendData("CHART", JSON.stringify(extracted));
      return extracted.length;
    }

    // If neither table nor ECharts global yielded rows yet, try toggling Table View
    window.jbvnlSelect30DaysAndTable();
    log("Switching to Table View / waiting for consumption data...");
    return 0;
  };

  window.jbvnlNavigateToProfile = function () {
    if (isOnLoginPage()) return false;
    const hash = (window.location.hash || "").toLowerCase();
    if (hash.includes("/profile")) {
      log("Already on Profile page (#/profile).");
      return true;
    }
    const link = document.querySelector('a[href="#/profile"], a[href*="profile"]');
    if (link && link.offsetParent !== null) {
      log("Opening View Profile (#/profile)...");
      link.click();
      return true;
    }
    try {
      log("Navigating directly to #/profile...");
      window.location.hash = "#/profile";
      return true;
    } catch (_) {}
    return false;
  };

  window.jbvnlExtractProfileData = function () {
    let consumerName = "";
    let availableBalance = "";

    try {
      const tables = document.querySelectorAll("div.table-responsive.table-sales table.table, table.table");
      tables.forEach((table) => {
        const rows = table.querySelectorAll("tr");
        rows.forEach((tr) => {
          const cells = tr.querySelectorAll("td");
          if (cells.length >= 2) {
            const label = (cells[0].innerText || "").trim().toLowerCase();
            const value = (cells[1].innerText || "").trim();
            if (!consumerName && label === "name" && value) {
              consumerName = value;
            }
            if (!availableBalance && label.includes("available balance") && value) {
              availableBalance = value;
            }
          }
        });
      });
    } catch (_) {}

    if (consumerName || availableBalance) {
      log("Captured Profile: Name=" + (consumerName ? "OK" : "—") + ", Balance=" + (availableBalance ? "OK" : "—"));
      sendProfile({ consumerName: consumerName, availableBalance: availableBalance });
      return true;
    }
    log("Profile details not ready yet.");
    return false;
  };

  window.jbvnlNavigateToEstimatedCon = function () {
    if (isOnLoginPage()) return false;
    const hash = (window.location.hash || "").toLowerCase();
    if (hash.includes("estimatedcon")) {
      log("Already on Estimated Consumption page (#/estimatedCon).");
      return true;
    }
    const link = document.querySelector('a[href="#/estimatedCon"], a[href*="estimatedCon"]');
    if (link && link.offsetParent !== null) {
      log("Opening View Estimated Consumption (#/estimatedCon)...");
      link.click();
      return true;
    }
    try {
      log("Navigating directly to #/estimatedCon...");
      window.location.hash = "#/estimatedCon";
      return true;
    } catch (_) {}
    return false;
  };

  window.jbvnlExtractEstimatedData = function () {
    let tillDate = "";
    let dailyAvg = "";
    let expectedMonthly = "";

    try {
      const rows = document.querySelectorAll("div.mobile-width table tr, table tr");
      rows.forEach((tr) => {
        const cells = tr.querySelectorAll("td");
        if (cells.length >= 2) {
          const label = (cells[0].innerText || "").trim().toLowerCase();
          const value = (cells[1].innerText || "").trim();
          if (!tillDate && label.includes("till date consumption")) {
            tillDate = value;
          } else if (!dailyAvg && label.includes("daily average consumption")) {
            dailyAvg = value;
          } else if (!expectedMonthly && label.includes("expected monthly consumption")) {
            expectedMonthly = value;
          }
        }
      });
    } catch (_) {}

    if (tillDate || dailyAvg || expectedMonthly) {
      log("Captured Estimated Consumption data from #/estimatedCon.");
      sendEstimate({
        tillDateConsumption: tillDate,
        dailyAverageConsumption: dailyAvg,
        expectedMonthlyConsumption: expectedMonthly
      });
      return true;
    }
    log("Estimated Consumption table not ready yet.");
    return false;
  };

  window.jbvnlNavigateToMonthlyBillHistory = function () {
    if (isOnLoginPage()) return false;
    const hash = (window.location.hash || "").toLowerCase();
    if (hash.includes("spmmonthlybillhistory")) {
      log("Already on Monthly Bill History (#/spmMonthlyBillhistory).");
      return true;
    }
    const link = document.querySelector('a[href="#/spmMonthlyBillhistory"], a[href*="spmMonthlyBillhistory"]');
    if (link && link.offsetParent !== null) {
      log("Opening Monthly Bill History (#/spmMonthlyBillhistory)...");
      link.click();
      return true;
    }
    try {
      log("Navigating directly to #/spmMonthlyBillhistory...");
      window.location.hash = "#/spmMonthlyBillhistory";
      return true;
    } catch (_) {}
    return false;
  };

  window.jbvnlExtractLastMonthlyBill = function () {
    // Switch to table_chart view if present so Angular renders all bill cells
    clickRadioByText((t) => t.includes("table_chart") || t.includes("table"));

    const readRows = () => {
      const results = [];
      const rows = document.querySelectorAll("table.mat-table tbody tr, table.cdk-table tbody tr");
      rows.forEach((tr) => {
        const monthEl = tr.querySelector("td.mat-column-blissueDt, td.cdk-column-blissueDt");
        const presEl = tr.querySelector("td.mat-column-prstKwhRdg, td.cdk-column-prstKwhRdg");
        const prevEl = tr.querySelector("td.mat-column-prevKwhRdg, td.cdk-column-prevKwhRdg");
        const unitsEl = tr.querySelector("td.mat-column-billUnits, td.cdk-column-billUnits");
        const balEl = tr.querySelector("td.mat-column-closingBalanceTemp, td.cdk-column-closingBalanceTemp");

        const billMonth = monthEl ? (monthEl.innerText || "").trim() : "";
        const presentKwh = presEl ? (presEl.innerText || "").trim() : "";
        const previousKwh = prevEl ? (prevEl.innerText || "").trim() : "";
        const billUnits = unitsEl ? (unitsEl.innerText || "").trim() : "";
        const closingBalance = balEl ? (balEl.innerText || "").trim() : "";

        if (billMonth || presentKwh || previousKwh || billUnits || closingBalance) {
          results.push({
            billMonth: billMonth,
            presentKwh: presentKwh,
            previousKwh: previousKwh,
            billUnits: billUnits,
            closingBalance: closingBalance
          });
        }
      });
      return results;
    };

    // Wait briefly for table_chart rendering, then read first (latest) row
    setTimeout(() => {
      try {
        const rows = readRows();
        if (rows.length > 0) {
          // Portal displays latest bill first; send row 0
          sendMonthlyBill(rows[0]);
          log("Captured Monthly Bill History (" + rows[0].billMonth + ")!");
        } else {
          log("Monthly Bill History table rows not ready yet.");
        }
      } catch (e) {
        log("Monthly bill extract error: " + (e && e.message ? e.message : e));
      }
    }, 600);

    return true;
  };

  window.jbvnlNavigateToTodaysDetails = function () {
    if (isOnLoginPage()) return false;
    const hash = (window.location.hash || "").toLowerCase();
    if (hash.includes("todaysdetails")) {
      log("Already on Today's Details (#/todaysDetails).");
      return true;
    }
    const link = document.querySelector('a[href="#/todaysDetails"], a[href*="todaysDetails"]');
    if (link && link.offsetParent !== null) {
      log("Opening View Today's Details (#/todaysDetails)...");
      link.click();
      return true;
    }
    try {
      log("Navigating directly to #/todaysDetails...");
      window.location.hash = "#/todaysDetails";
      return true;
    } catch (_) {}
    return false;
  };

  window.jbvnlExtractTodaysDetails = function () {
    let forecast = "";
    let readingDateTime = "";

    try {
      const rows = document.querySelectorAll(".table-responsive.table-sales table.table tr, table.table tr");
      rows.forEach((tr) => {
        const labelEl = tr.querySelector("td.text") || tr.querySelector("td:nth-child(1)");
        const valEl = tr.querySelector("td.text-right") || tr.querySelector("td:nth-child(2)");
        if (!labelEl || !valEl) return;

        const label = (labelEl.innerText || "").trim().toLowerCase();
        const value = (valEl.innerText || "").trim();
        if (!forecast && label.includes("present month consumption forecast") && value) {
          forecast = value;
        } else if (!readingDateTime && label.includes("date and time of reading") && value) {
          readingDateTime = value;
        }
      });
    } catch (_) {}

    if (forecast || readingDateTime) {
      log("Captured Forecast & Reading Date/Time from #/todaysDetails!");
      sendTodaysDetails({
        forecast: forecast,
        readingDateTime: readingDateTime
      });
      return true;
    }
    log("Today's Details table not ready yet.");
    return false;
  };

  log("Automation script ready.");
})();

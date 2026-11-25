const API = "/api";
const TOKEN_KEY = "saldo_access_token";
const authView = document.querySelector("#authView");
const appView = document.querySelector("#appView");
const toast = document.querySelector("#toast");
const authForm = document.querySelector("#authForm");
let registering = false;
let monthCursor = new Date(new Date().getFullYear(), new Date().getMonth(), 1);
let currentDashboard = { accounts: [], transactions: [], scheduledPayments: [] };
let toastTimer;

function escapeHtml(value) {
  return String(value).replace(/[&<>"']/g, (character) => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
  })[character]);
}

function localDate(date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(date.getDate()).padStart(2, "0")}`;
}

function monthRange(date) {
  return {
    from: localDate(new Date(date.getFullYear(), date.getMonth(), 1)),
    to: localDate(new Date(date.getFullYear(), date.getMonth() + 1, 0))
  };
}

function money(amount, currency = "USD") {
  return new Intl.NumberFormat("es-EC", { style: "currency", currency }).format(Number(amount));
}

function showToast(message, isError = false) {
  toast.textContent = message;
  toast.classList.toggle("error", isError);
  toast.classList.add("show");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => toast.classList.remove("show"), 3400);
}

async function api(path, options = {}) {
  const headers = new Headers(options.headers || {});
  const token = sessionStorage.getItem(TOKEN_KEY);
  if (token) headers.set("Authorization", `Bearer ${token}`);
  if (options.body) headers.set("Content-Type", "application/json");
  const response = await fetch(`${API}${path}`, { ...options, headers });
  if (response.status === 401 && token) {
    logout();
    throw new Error("Tu sesión terminó. Ingresa de nuevo.");
  }
  if (!response.ok) {
    let message = `No se pudo completar la solicitud (${response.status}).`;
    try {
      const problem = await response.json();
      message = problem.detail || problem.message || message;
    } catch { /* La respuesta no incluía un mensaje JSON. */ }
    throw new Error(message);
  }
  if (response.status === 204) return null;
  return response.json();
}

function setAuthMode(createAccount) {
  registering = createAccount;
  document.querySelector("#authEyebrow").textContent = createAccount ? "EMPIEZA CON BUEN PIE" : "QUÉ BUENO VERTE";
  document.querySelector("#authTitle").textContent = createAccount ? "Crea tu espacio" : "Inicia sesión";
  document.querySelector("#authDescription").textContent = createAccount
    ? "Tus finanzas, ordenadas desde el primer día."
    : "Ingresa a tu espacio financiero personal.";
  document.querySelector("#authSubmit").innerHTML = createAccount
    ? "Crear mi cuenta <span>→</span>"
    : "Entrar a mi cuenta <span>→</span>";
  document.querySelector("#switchPrompt").textContent = createAccount ? "¿Ya tienes una cuenta?" : "¿Primera vez por aquí?";
  document.querySelector("#switchMode").textContent = createAccount ? "Iniciar sesión" : "Crear una cuenta";
  document.querySelector("#passwordInput").autocomplete = createAccount ? "new-password" : "current-password";
}

function logout() {
  sessionStorage.removeItem(TOKEN_KEY);
  appView.hidden = true;
  authView.hidden = false;
  authForm.reset();
}

function paymentIcon(type) {
  return ({ BANK: "▤", CASH: "◉", SAVINGS: "✳", CREDIT_CARD: "▣", LOAN: "↗" })[type] || "◫";
}

async function loadDashboard() {
  const { from, to } = monthRange(monthCursor);
  const data = await api(`/dashboard?from=${from}&to=${to}`);
  currentDashboard = data;
  renderDashboard(data);
}

function renderDashboard(data) {
  const { from, to } = monthRange(monthCursor);
  document.querySelector("#monthLabel").textContent = new Intl.DateTimeFormat("es-EC", { month: "long", year: "numeric" }).format(monthCursor);
  document.querySelector("#monthLabel").textContent = document.querySelector("#monthLabel").textContent.replace(/^./, (letter) => letter.toUpperCase());
  document.querySelector("#accountCount").textContent = data.accounts.length;
  const incomeCount = data.transactions.filter((transaction) => transaction.type === "INCOME").length;
  document.querySelector("#incomeCount").textContent = incomeCount;
  document.querySelector("#pendingCount").textContent = data.scheduledPayments.filter((payment) => payment.status === "PENDING").length;

  const email = parseJwt(sessionStorage.getItem(TOKEN_KEY))?.sub || "usuario";
  const firstName = email.split("@")[0].split(/[._-]/)[0];
  document.querySelector("#welcomeText").textContent = `Hola, ${firstName}. Vamos a organizar tus cuentas.`;
  document.querySelector("#userInitial").textContent = firstName.slice(0, 1).toUpperCase();

  const accounts = document.querySelector("#accountList");
  accounts.innerHTML = data.accounts.length ? data.accounts.map((account) => `
    <article class="account-card">
      <div class="account-type"><span class="account-symbol">${paymentIcon(account.type)}</span>${escapeHtml(account.type.replaceAll("_", " "))}</div>
      <p class="account-name">${escapeHtml(account.name)}</p>
      <span class="account-balance">${money(account.balance, account.currency)}</span>
    </article>`).join("") : `<div class="empty-state">Todavía no tienes cuentas. Agrega una para empezar a registrar tus finanzas.</div>`;

  document.querySelectorAll(".account-options").forEach((select) => {
    const previous = select.value;
    select.innerHTML = data.accounts.map((account) =>
      `<option value="${account.id}">${escapeHtml(account.name)} · ${escapeHtml(account.currency)}</option>`
    ).join("");
    if (data.accounts.some((account) => String(account.id) === previous)) select.value = previous;
    select.disabled = data.accounts.length === 0;
  });
  document.querySelectorAll("[data-focus-form]").forEach((button) => {
    const form = document.getElementById(button.dataset.focusForm);
    button.disabled = data.accounts.length === 0 && form.id !== "accountForm";
    button.title = button.disabled ? "Primero agrega una cuenta" : "";
  });

  renderCalendar(data.scheduledPayments);
  renderPayments(data.scheduledPayments);
  renderTransactions(data.transactions);
  for (const form of document.querySelectorAll("#transactionForm, #paymentForm")) {
    form.querySelector('button[type="submit"]').disabled = data.accounts.length === 0;
  }
  const today = localDate(new Date());
  document.querySelector('#transactionForm [name="date"]').value ||= today;
  document.querySelector('#paymentForm [name="dueDate"]').value ||= today;
}

function renderCalendar(payments) {
  const year = monthCursor.getFullYear();
  const month = monthCursor.getMonth();
  const firstDay = new Date(year, month, 1);
  const offset = (firstDay.getDay() + 6) % 7;
  const daysInMonth = new Date(year, month + 1, 0).getDate();
  const previousMonthDays = new Date(year, month, 0).getDate();
  const today = localDate(new Date());
  const dueDates = new Set(payments.map((payment) => payment.dueDate));
  const cells = [];

  for (let index = 0; index < 42; index++) {
    let date;
    let day;
    let outside = false;
    if (index < offset) {
      day = previousMonthDays - offset + index + 1;
      date = localDate(new Date(year, month - 1, day));
      outside = true;
    } else if (index >= offset + daysInMonth) {
      day = index - offset - daysInMonth + 1;
      date = localDate(new Date(year, month + 1, day));
      outside = true;
    } else {
      day = index - offset + 1;
      date = localDate(new Date(year, month, day));
    }
    const classes = ["calendar-day", outside ? "outside" : "", date === today ? "today" : "", dueDates.has(date) ? "has-payment" : ""].filter(Boolean).join(" ");
    cells.push(`<button class="${classes}" type="button" data-calendar-date="${date}" aria-label="${date}${dueDates.has(date) ? ", con pago programado" : ""}"><span class="day-number">${day}</span><span class="calendar-dots">${dueDates.has(date) ? "<i></i>" : ""}</span></button>`);
  }
  document.querySelector("#calendarGrid").innerHTML = cells.join("");
  document.querySelector("#calendarPaymentCount").textContent = payments.length
    ? `${payments.length} pago${payments.length === 1 ? "" : "s"} este mes`
    : "Sin pagos programados";
}

function renderPayments(payments) {
  const list = document.querySelector("#paymentList");
  if (!payments.length) {
    list.innerHTML = `<div class="empty-state">No hay pagos programados para este mes. Agenda uno y aparecerá aquí.</div>`;
    return;
  }
  list.innerHTML = payments.map((payment) => `
    <article class="payment-row" data-payment-date="${payment.dueDate}">
      <div class="payment-date">${new Intl.DateTimeFormat("es-EC", { day: "2-digit", month: "short" }).format(new Date(`${payment.dueDate}T12:00:00`))}</div>
      <div class="row-icon">◷</div>
      <div class="row-main"><div class="row-title">${escapeHtml(payment.name)}</div><div class="row-subtitle">${escapeHtml(payment.accountName)} · ${payment.status === "PENDING" ? "Pendiente" : payment.status === "PAID" ? "Pagado" : "Cancelado"}</div></div>
      <div class="row-amount">${money(payment.amount, payment.currency)}</div>
      <button class="pay-button" type="button" data-pay-id="${payment.id}" ${payment.status !== "PENDING" ? "disabled" : ""}>${payment.status === "PENDING" ? "Marcar pagado" : "✓ Pagado"}</button>
    </article>`).join("");
}

function renderTransactions(transactions) {
  const list = document.querySelector("#transactionList");
  if (!transactions.length) {
    list.innerHTML = `<div class="empty-state">Aún no hay movimientos este mes. Registra tu primer ingreso o gasto.</div>`;
    return;
  }
  const accounts = new Map(currentDashboard.accounts.map((account) => [account.id, account]));
  list.innerHTML = transactions.map((transaction) => {
    const account = accounts.get(transaction.accountId);
    const income = transaction.type === "INCOME";
    const formattedDate = new Intl.DateTimeFormat("es-EC", { day: "2-digit", month: "short" }).format(new Date(`${transaction.date}T12:00:00`));
    return `<article class="transaction-row">
      <div class="row-icon">${income ? "↗" : "↘"}</div>
      <div class="row-main"><div class="row-title">${escapeHtml(transaction.description)}</div><div class="row-subtitle">${escapeHtml(transaction.category)} · ${escapeHtml(account?.name || "Cuenta")} · ${formattedDate}</div></div>
      <div class="row-amount ${income ? "income" : ""}">${income ? "+" : "−"}${money(transaction.amount, account?.currency || "USD")}</div>
    </article>`;
  }).join("");
}

function parseJwt(token) {
  try { return JSON.parse(atob(token.split(".")[1].replace(/-/g, "+").replace(/_/g, "/"))); }
  catch { return null; }
}

async function withForm(form, path, onSuccess) {
  const submit = form.querySelector('button[type="submit"]');
  submit.disabled = true;
  try {
    const values = Object.fromEntries(new FormData(form).entries());
    await api(path, { method: "POST", body: JSON.stringify(values) });
    form.reset();
    const today = localDate(new Date());
    const dateInput = form.querySelector('[name="date"], [name="dueDate"]');
    if (dateInput) dateInput.value = today;
    showToast("Listo. Tus datos se guardaron correctamente.");
    await onSuccess();
  } catch (error) {
    showToast(error.message, true);
  } finally {
    submit.disabled = false;
  }
}

document.querySelector("#switchMode").addEventListener("click", () => setAuthMode(!registering));
authForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  const submit = document.querySelector("#authSubmit");
  submit.disabled = true;
  try {
    const credentials = Object.fromEntries(new FormData(authForm).entries());
    const result = await api(`/auth/${registering ? "register" : "login"}`, { method: "POST", body: JSON.stringify(credentials) });
    sessionStorage.setItem(TOKEN_KEY, result.accessToken);
    authView.hidden = true;
    appView.hidden = false;
    await loadDashboard();
  } catch (error) {
    showToast(error.message, true);
  } finally {
    submit.disabled = false;
  }
});

document.querySelector("#logoutButton").addEventListener("click", logout);
document.querySelector("#topLogoutButton").addEventListener("click", logout);
document.querySelector("#previousMonth").addEventListener("click", async () => {
  monthCursor = new Date(monthCursor.getFullYear(), monthCursor.getMonth() - 1, 1);
  try { await loadDashboard(); } catch (error) { showToast(error.message, true); }
});
document.querySelector("#nextMonth").addEventListener("click", async () => {
  monthCursor = new Date(monthCursor.getFullYear(), monthCursor.getMonth() + 1, 1);
  try { await loadDashboard(); } catch (error) { showToast(error.message, true); }
});
document.querySelector("#accountForm").addEventListener("submit", (event) => {
  event.preventDefault();
  withForm(event.currentTarget, "/accounts", loadDashboard);
});
document.querySelector("#transactionForm").addEventListener("submit", (event) => {
  event.preventDefault();
  withForm(event.currentTarget, "/transactions", loadDashboard);
});
document.querySelector("#paymentForm").addEventListener("submit", (event) => {
  event.preventDefault();
  withForm(event.currentTarget, "/payments", loadDashboard);
});
document.querySelector("#paymentList").addEventListener("click", async (event) => {
  const button = event.target.closest("[data-pay-id]");
  if (!button || button.disabled) return;
  button.disabled = true;
  try {
    await api(`/payments/${button.dataset.payId}/pay`, { method: "POST" });
    showToast("Pago registrado y saldo actualizado.");
    await loadDashboard();
  } catch (error) {
    showToast(error.message, true);
    button.disabled = false;
  }
});
document.querySelector("#calendarGrid").addEventListener("click", (event) => {
  const button = event.target.closest("[data-calendar-date]");
  if (!button) return;
  const date = button.dataset.calendarDate;
  document.querySelectorAll(".calendar-day.selected").forEach((day) => day.classList.remove("selected"));
  button.classList.add("selected");
  document.querySelectorAll(".payment-row").forEach((row) => {
    row.hidden = row.dataset.paymentDate !== date;
  });
  const hasPayments = currentDashboard.scheduledPayments.some((payment) => payment.dueDate === date);
  if (!hasPayments) showToast("No hay pagos programados para este día.");
});
document.querySelectorAll("[data-focus-form]").forEach((button) => {
  button.addEventListener("click", () => {
    document.getElementById(button.dataset.focusForm).scrollIntoView({ behavior: "smooth", block: "center" });
  });
});

for (const link of document.querySelectorAll(".nav-link")) {
  link.addEventListener("click", () => {
    document.querySelectorAll(".nav-link.active").forEach((item) => item.classList.remove("active"));
    link.classList.add("active");
  });
}

if (sessionStorage.getItem(TOKEN_KEY)) {
  authView.hidden = true;
  appView.hidden = false;
  loadDashboard().catch((error) => showToast(error.message, true));
}

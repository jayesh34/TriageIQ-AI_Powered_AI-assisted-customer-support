(() => {
  const state = {
    token: null, role: null, tenantSlug: null, ticketId: null, tickets: [],
    passwordAction: null, workspaceSearchTimer: null, workspaceSearchSequence: 0
  };
  const $ = (selector) => document.querySelector(selector);
  const loginPanel = $("#login-panel");
  const workspace = $("#workspace");
  const notice = $("#notice");

  function setNotice(message, isError = false) {
    notice.textContent = message;
    notice.classList.toggle("error", isError);
  }

  function decodeRole(token) {
    try {
      const payload = JSON.parse(atob(token.split(".")[1].replace(/-/g, "+").replace(/_/g, "/")));
      const roles = payload.roles || [];
      return roles[0] || "";
    } catch {
      return "";
    }
  }

  async function api(path, options = {}) {
    const headers = new Headers(options.headers || {});
    if (state.token) headers.set("Authorization", `Bearer ${state.token}`);
    if (options.body && !(options.body instanceof FormData)) {
      headers.set("Content-Type", "application/json");
    }
    const response = await fetch(path, { ...options, headers });
    if (!response.ok) {
      let message = `Request failed (${response.status})`;
      try {
        const problem = await response.json();
        message = problem.detail || message;
        if (problem.errors?.length) {
          message += `: ${problem.errors.map((error) => `${error.field} ${error.message}`).join(", ")}`;
        }
      } catch {
        // Keep the HTTP status when the server does not return a JSON problem.
      }
      if (response.status === 401) signOut();
      throw new Error(message);
    }
    if (response.status === 204 || response.status === 202 && response.headers.get("content-length") === "0") {
      return null;
    }
    const contentType = response.headers.get("content-type") || "";
    return contentType.includes("application/json") ? response.json() : null;
  }

  async function publicApi(path, body) {
    const response = await fetch(path, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body)
    });
    let payload = {};
    try {
      payload = await response.json();
    } catch {
      if (response.ok) return null;
    }
    if (!response.ok) {
      throw new Error(payload.detail || `Request failed (${response.status})`);
    }
    return payload;
  }

  async function searchWorkspaces(query) {
    const options = $("#workspace-options");
    const help = $("#workspace-search-help");
    const sequence = ++state.workspaceSearchSequence;
    options.replaceChildren();
    if (query.length < 2) {
      help.textContent = "Type at least 2 characters to find an existing company workspace.";
      return;
    }

    try {
      const response = await fetch(`/api/auth/workspaces?q=${encodeURIComponent(query)}`);
      if (!response.ok) throw new Error(`Workspace search failed (${response.status}).`);
      const workspaces = await response.json();
      if (sequence !== state.workspaceSearchSequence) return;
      workspaces.forEach((workspace) => {
        const option = document.createElement("option");
        option.value = workspace.workspaceSlug;
        option.label = workspace.companyName;
        options.append(option);
      });
      help.textContent = workspaces.length
        ? "Choose your company from the suggestions, or enter its exact workspace slug."
        : "No matching active workspace found. Check the company name or ask its administrator for the workspace slug.";
    } catch (error) {
      if (sequence === state.workspaceSearchSequence) {
        help.textContent = error.message;
      }
    }
  }

  function showAuthPanel(panelId) {
    $("#login-options").classList.toggle("hidden", panelId !== "login-options");
    document.querySelectorAll(".auth-panel").forEach((panel) => {
      panel.classList.toggle("hidden", panel.id !== panelId);
    });
    $("#auth-notice").textContent = "";
    $("#auth-problem").textContent = "";
  }

  function showAuthSuccess(message) {
    $("#auth-notice").textContent = message;
    $("#auth-problem").textContent = "";
  }

  function getActionToken() {
    const fragment = new URLSearchParams(window.location.hash.slice(1));
    const query = new URLSearchParams(window.location.search);
    return fragment.get("token") || query.get("token");
  }

  function initializeAuthRoute() {
    const path = window.location.pathname;
    if (path === "/signup/company") {
      showAuthPanel("company-signup-panel");
      return;
    }
    if (path === "/signup" || path.startsWith("/signup/")) {
      const workspaceSlug = path.startsWith("/signup/")
        ? decodeURIComponent(path.slice("/signup/".length))
        : "";
      if (workspaceSlug && workspaceSlug !== "company") {
        $("#customer-signup-form").elements.namedItem("workspaceSlug").value = workspaceSlug;
        searchWorkspaces(workspaceSlug);
      }
      showAuthPanel("customer-signup-panel");
      return;
    }
    if (path === "/verify-email") {
      showAuthPanel("verification-panel");
      const token = getActionToken();
      if (!token) {
        $("#verification-title").textContent = "Verification link is missing";
        $("#verification-message").textContent = "Request a new verification email and use the latest link.";
        return;
      }
      publicApi("/api/auth/verify-email", { token })
        .then((result) => {
          $("#verification-title").textContent = result.status === "WORKSPACE_CREATED"
            ? "Workspace ready" : "Email verified";
          $("#verification-message").textContent = result.status === "WORKSPACE_CREATED"
            ? `Your workspace "${result.workspaceSlug}" and administrator account are ready.`
            : "Your account is verified. You can now sign in.";
          if (result.workspaceSlug) {
            $("#login-form").elements.tenantSlug.value = result.workspaceSlug;
          }
          $("#verification-login").classList.remove("hidden");
        })
        .catch((error) => {
          $("#verification-title").textContent = "We couldn't verify this link";
          $("#verification-message").textContent = error.message;
        });
      return;
    }
    if (path === "/reset-password" || path === "/accept-invitation") {
      state.passwordAction = path === "/reset-password" ? "reset" : "invitation";
      $("#password-action-title").textContent = state.passwordAction === "reset"
        ? "Choose a new password" : "Accept your invitation";
      $("#password-action-description").textContent = state.passwordAction === "reset"
        ? "Use a unique password with at least 12 characters."
        : "Set a password to activate your invited team account.";
      $("#password-action-submit").textContent = state.passwordAction === "reset"
        ? "Update password" : "Set password and join";
      showAuthPanel("password-action-panel");
      if (!getActionToken()) {
        $("#password-action-error").textContent = "This link is missing its security token.";
      }
    }
  }

  function signOut() {
    state.token = null;
    state.role = null;
    state.tenantSlug = null;
    state.ticketId = null;
    workspace.classList.add("hidden");
    $("#session").classList.add("hidden");
    loginPanel.classList.remove("hidden");
    $("#ticket-list").replaceChildren();
    $("#ticket-detail").replaceChildren();
    $("#ticket-search").value = "";
    $("#user-list").replaceChildren();
    $("#integration-list").replaceChildren();
    $("#integration-secret-card").classList.add("hidden");
    document.querySelectorAll('[data-view="users"], [data-view="knowledge"], [data-view="integrations"], .admin-nav-caption, .admin-tabs')
      .forEach((item) => item.classList.add("hidden"));
    showAuthPanel("login-options");
  }

  function switchView(name) {
    document.querySelectorAll(".tab").forEach((tab) => {
      tab.classList.toggle("active", tab.dataset.view === name);
    });
    document.querySelectorAll(".view").forEach((view) => {
      view.classList.toggle("hidden", view.id !== `view-${name}`);
    });
    setNotice("");
    if (name === "tickets") loadTickets();
    if (name === "users") loadUsers();
    if (name === "integrations") loadIntegrations();
  }

  async function loadTickets() {
    const list = $("#ticket-list");
    list.replaceChildren();
    try {
      const result = await api("/api/tickets?page=0&size=50&sort=createdAt,desc");
      state.tickets = result.content || [];
      $("#ticket-count").textContent =
        `${result.page?.totalElements ?? result.totalElements ?? state.tickets.length}`;
      renderTicketList();
      if (!state.ticketId && state.tickets.length) await loadTicket(state.tickets[0].id);
    } catch (error) {
      setNotice(error.message, true);
    }
  }

  async function loadUsers() {
    const list = $("#user-list");
    list.replaceChildren();
    try {
      const users = await api("/api/admin/users");
      const manageable = users.filter((user) => ["AGENT", "LEAD"].includes(user.role));
      if (!manageable.length) {
        list.textContent = "No agents or leads have been invited yet.";
        list.className = "admin-list empty-list";
        return;
      }
      list.className = "admin-list";
      manageable.forEach((user) => {
        const row = document.createElement("div");
        row.className = "admin-row";
        const main = document.createElement("div");
        main.className = "admin-row-main";
        const name = document.createElement("strong");
        name.textContent = user.fullName;
        const email = document.createElement("span");
        email.textContent = `${user.email} · ${user.role}`;
        main.append(name, email);
        const actions = document.createElement("div");
        actions.className = "admin-row-actions";
        const badge = document.createElement("span");
        badge.className = `admin-status${user.active && user.emailVerified ? " active" : ""}`;
        badge.textContent = !user.emailVerified
          ? "Invitation pending"
          : user.active ? "Active" : "Deactivated";
        actions.append(badge);
        if (!user.emailVerified) {
          const resend = document.createElement("button");
          resend.className = "button button-secondary";
          resend.type = "button";
          resend.textContent = "Resend invite";
          resend.addEventListener("click", async () => {
            try {
              await api(`/api/admin/users/${encodeURIComponent(user.userId)}/invitation`, {
                method: "POST"
              });
              setNotice(`Invitation resent to ${user.email}.`);
            } catch (error) {
              setNotice(error.message, true);
            }
          });
          actions.append(resend);
        }
        const toggle = document.createElement("button");
        toggle.className = "button button-secondary";
        toggle.type = "button";
        toggle.textContent = user.active ? "Deactivate" : "Activate";
        toggle.disabled = !user.emailVerified;
        toggle.addEventListener("click", async () => {
          try {
            await api(`/api/admin/users/${encodeURIComponent(user.userId)}`, {
              method: "PATCH",
              body: JSON.stringify({ active: !user.active })
            });
            await loadUsers();
            setNotice(`${user.fullName}'s account was ${user.active ? "deactivated" : "activated"}.`);
          } catch (error) {
            setNotice(error.message, true);
          }
        });
        const role = document.createElement("select");
        role.setAttribute("aria-label", `Role for ${user.fullName}`);
        ["AGENT", "LEAD"].forEach((value) => {
          const option = document.createElement("option");
          option.value = value;
          option.textContent = value;
          option.selected = user.role === value;
          role.append(option);
        });
        role.addEventListener("change", async () => {
          try {
            await api(`/api/admin/users/${encodeURIComponent(user.userId)}`, {
              method: "PATCH",
              body: JSON.stringify({ role: role.value })
            });
            await loadUsers();
            setNotice(`${user.fullName}'s role was updated.`);
          } catch (error) {
            setNotice(error.message, true);
          }
        });
        actions.append(role, toggle);
        row.append(main, actions);
        list.append(row);
      });
    } catch (error) {
      setNotice(error.message, true);
    }
  }

  function showIntegrationSecret(integration) {
    const endpoint = integration.endpoint.replace(
      "{workspaceSlug}", encodeURIComponent(state.tenantSlug));
    $("#new-integration-url").value = `${window.location.origin}${endpoint}`;
    $("#new-integration-secret").value = integration.secret;
    $("#integration-secret-card").classList.remove("hidden");
    $("#integration-secret-card").scrollIntoView({ behavior: "smooth", block: "nearest" });
    setNotice("Copy the signing secret to a secure location. It is only shown once.");
  }

  async function loadIntegrations() {
    const list = $("#integration-list");
    list.replaceChildren();
    try {
      const integrations = await api("/api/admin/integrations");
      if (!integrations.length) {
        list.textContent = "No integrations configured for this workspace.";
        list.className = "admin-list empty-list";
        return;
      }
      list.className = "admin-list";
      integrations.forEach((integration) => {
        const row = document.createElement("div");
        row.className = "admin-row";
        const main = document.createElement("div");
        main.className = "admin-row-main";
        const name = document.createElement("strong");
        name.textContent = `${integration.displayName} · ${integration.source}`;
        const endpoint = document.createElement("span");
        endpoint.className = "integration-endpoint";
        endpoint.textContent = `${window.location.origin}${integration.endpoint.replace(
          "{workspaceSlug}", encodeURIComponent(state.tenantSlug))}`;
        main.append(name, endpoint);
        const actions = document.createElement("div");
        actions.className = "admin-row-actions";
        const badge = document.createElement("span");
        badge.className = `admin-status${integration.active ? " active" : ""}`;
        badge.textContent = integration.active ? "Active" : "Disabled";
        const rotate = document.createElement("button");
        rotate.className = "button button-secondary";
        rotate.type = "button";
        rotate.textContent = "Rotate secret";
        rotate.addEventListener("click", async () => {
          try {
            const rotated = await api(
              `/api/admin/integrations/${encodeURIComponent(integration.id)}/rotate`,
              { method: "POST" });
            showIntegrationSecret(rotated);
          } catch (error) {
            setNotice(error.message, true);
          }
        });
        const toggle = document.createElement("button");
        toggle.className = "button button-secondary";
        toggle.type = "button";
        toggle.textContent = integration.active ? "Disable" : "Enable";
        toggle.addEventListener("click", async () => {
          try {
            await api(`/api/admin/integrations/${encodeURIComponent(integration.id)}`, {
              method: "PATCH",
              body: JSON.stringify({ active: !integration.active })
            });
            await loadIntegrations();
            setNotice(`Integration ${integration.active ? "disabled" : "enabled"}.`);
          } catch (error) {
            setNotice(error.message, true);
          }
        });
        actions.append(badge, rotate, toggle);
        row.append(main, actions);
        list.append(row);
      });
    } catch (error) {
      setNotice(error.message, true);
    }
  }

  function renderTicketList() {
    const list = $("#ticket-list");
    const query = $("#ticket-search").value.trim().toLowerCase();
    const visibleTickets = state.tickets.filter((ticket) =>
      `${ticket.subject || ""} ${ticket.category || ""} ${ticket.status || ""}`
        .toLowerCase()
        .includes(query));
    list.replaceChildren();
    if (!visibleTickets.length) {
      const empty = document.createElement("p");
      empty.className = "empty-list";
      empty.textContent = state.tickets.length
        ? "No tickets match your search. Try another subject or category."
        : "No tickets yet. Create a ticket to get started.";
      list.append(empty);
      return;
    }
    visibleTickets.forEach((ticket) => {
      const row = document.createElement("button");
      row.type = "button";
      row.className = `ticket-row${ticket.id === state.ticketId ? " selected" : ""}`;
      row.dataset.ticketId = ticket.id;
      row.setAttribute("aria-label", `${ticket.subject || "Untitled ticket"}, ${ticket.status || "status unknown"}`);
      const title = document.createElement("span");
      title.className = "ticket-row-title";
      title.textContent = ticket.subject || "Untitled ticket";
      const meta = document.createElement("span");
      meta.className = "ticket-row-meta";
      meta.textContent = ticket.category || "Category not set";
      const bottom = document.createElement("span");
      bottom.className = "ticket-row-bottom";
      const stateLabel = document.createElement("span");
      stateLabel.className = "ticket-row-state";
      stateLabel.textContent = (ticket.status || "In progress").replace(/_/g, " ");
      const badge = document.createElement("span");
      badge.className = `badge priority-${ticket.priority || ""}`;
      badge.textContent = ticket.priority ? `Priority ${ticket.priority}` : "No priority";
      const date = document.createElement("span");
      date.className = "ticket-row-date";
      date.textContent = ticket.createdAt
        ? new Date(ticket.createdAt).toLocaleDateString()
        : "";
      bottom.append(stateLabel, badge, date);
      row.append(title, meta, bottom);
      row.addEventListener("click", () => loadTicket(ticket.id));
      list.append(row);
    });
  }

  function shortId(value) {
    return value ? `${value.slice(0, 8)}…` : "Not assigned";
  }

  function addField(container, label, value) {
    const field = document.createElement("div");
    field.className = "detail-field";
    const heading = document.createElement("span");
    heading.textContent = label;
    const content = document.createElement("span");
    content.textContent = value == null || value === "" ? "—" : String(value);
    field.append(heading, content);
    container.append(field);
  }

  async function loadTicket(id) {
    state.ticketId = id;
    try {
      const ticket = await api(`/api/tickets/${encodeURIComponent(id)}`);
      const detail = $("#ticket-detail");
      detail.replaceChildren();
      const detailHeading = document.createElement("div");
      detailHeading.className = "ticket-detail-heading";
      const titleBlock = document.createElement("div");
      const title = document.createElement("h2");
      title.textContent = ticket.subject || "Ticket";
      const ticketId = document.createElement("p");
      ticketId.className = "ticket-id";
      ticketId.textContent = `Ticket ${ticket.id} · submitted ${ticket.createdAt ? new Date(ticket.createdAt).toLocaleString() : "date unavailable"}`;
      titleBlock.append(title, ticketId);
      const status = document.createElement("span");
      status.className = `badge priority-${ticket.priority || ""}`;
      status.textContent = ticket.priority
        ? `${ticket.status} · ${ticket.priority}`
        : ticket.status || "Status unavailable";
      detailHeading.append(titleBlock, status);
      const grid = document.createElement("div");
      grid.className = "detail-grid";
      addField(grid, "Status", ticket.status);
      addField(grid, "Priority", ticket.priority);
      addField(grid, "Category", ticket.category);
      addField(grid, "Sentiment", ticket.sentiment);
      addField(grid, "Confidence", ticket.aiConfidence);
      addField(grid, "Assigned agent", shortId(ticket.assignedAgentId));
      const bodyWrap = document.createElement("div");
      bodyWrap.className = "detail-body-wrap";
      const bodyLabel = document.createElement("span");
      bodyLabel.className = "detail-body-label";
      bodyLabel.textContent = "Customer issue";
      const body = document.createElement("div");
      body.className = "detail-body";
      body.textContent = ticket.bodyMasked || "";
      bodyWrap.append(bodyLabel, body);
      detail.append(detailHeading, grid, bodyWrap);

      if (["AGENT", "LEAD", "ADMIN"].includes(state.role)) {
        const actions = document.createElement("div");
        actions.className = "detail-actions";
        if (["DRAFT_READY", "APPROVED"].includes(ticket.status)) {
          await addDraftActions(actions, id);
        }
        if (state.role === "AGENT" && ["MANUAL_QUEUE", "ROUTED"].includes(ticket.status)) {
          addManualReplyComposer(actions, id);
        }
        if (state.role === "LEAD") addAssignActions(actions, id);
        detail.append(actions);
      }
      document.querySelectorAll(".ticket-row").forEach((row) => {
        row.classList.toggle("selected", row.dataset.ticketId === ticket.id);
      });
    } catch (error) {
      setNotice(error.message, true);
    }
  }

  async function addDraftActions(container, ticketId) {
    try {
      const draft = await api(`/api/tickets/${encodeURIComponent(ticketId)}/draft`);
      const label = document.createElement("div");
      label.className = "draft-label";
      const title = document.createElement("strong");
      title.textContent = "Suggested reply";
      const description = document.createElement("span");
      description.textContent = `Review status: ${draft.status.replace(/_/g, " ").toLowerCase()} · Email: ${draft.deliveryStatus.replace(/_/g, " ").toLowerCase()}`;
      label.append(title, description);
      const textarea = document.createElement("textarea");
      textarea.value = draft.approvedDraft || draft.maskedDraft || "";
      textarea.maxLength = 20000;
      textarea.readOnly = !(state.role === "AGENT" && draft.status === "PENDING_REVIEW");
      container.append(label, textarea);
      if (draft.status === "PENDING_REVIEW" && state.role === "AGENT") {
        const approve = document.createElement("button");
        approve.className = "button button-primary";
        approve.type = "button";
        approve.textContent = "Approve and queue email";
        approve.addEventListener("click", async () => {
          try {
            const result = await api(`/api/tickets/${encodeURIComponent(ticketId)}/draft/approve`, {
              method: "POST",
              body: JSON.stringify({ approvedDraft: textarea.value })
            });
            setNotice(`Reply approved. Email delivery: ${result.deliveryStatus}`);
            await loadTicket(ticketId);
            await loadTickets();
          } catch (error) {
            setNotice(error.message, true);
          }
        });
        container.append(approve);
      }
    } catch (error) {
      if (!error.message.includes("Draft not found")) setNotice(error.message, true);
    }
  }

  function addManualReplyComposer(container, ticketId) {
    const form = document.createElement("form");
    form.className = "form";
    const label = document.createElement("label");
    label.textContent = "Write a customer reply";
    const reply = document.createElement("textarea");
    reply.name = "replyText";
    reply.required = true;
    reply.maxLength = 20000;
    reply.rows = 5;
    reply.placeholder = "Write a response based on verified customer or order information.";
    const help = document.createElement("small");
    help.textContent = "The reply is saved as a draft. Review and approve it before email delivery.";
    const submit = document.createElement("button");
    submit.className = "button button-primary";
    submit.type = "submit";
    submit.textContent = "Save reply draft";
    label.append(reply, help);
    form.append(label, submit);
    form.addEventListener("submit", async (event) => {
      event.preventDefault();
      submit.disabled = true;
      try {
        await api(`/api/tickets/${encodeURIComponent(ticketId)}/draft`, {
          method: "POST",
          body: JSON.stringify({ replyText: reply.value })
        });
        setNotice("Reply saved. Review and approve it before sending.");
        await loadTicket(ticketId);
      } catch (error) {
        setNotice(error.message, true);
        submit.disabled = false;
      }
    });
    container.append(form);
  }

  function addAssignActions(container, ticketId) {
    const label = document.createElement("strong");
    label.textContent = "Assignment";
    const hint = document.createElement("span");
    hint.className = "muted";
    hint.textContent = "Enter the team and/or agent ID supplied by your administrator.";
    const row = document.createElement("div");
    row.className = "action-row";
    const teamId = document.createElement("input");
    teamId.placeholder = "Team ID (optional)";
    const agentId = document.createElement("input");
    agentId.placeholder = "Agent ID (optional)";
    const save = document.createElement("button");
    save.className = "button button-secondary";
    save.type = "button";
    save.textContent = "Assign";
    save.addEventListener("click", async () => {
      try {
        const payload = {};
        if (teamId.value.trim()) payload.teamId = teamId.value.trim();
        if (agentId.value.trim()) payload.agentId = agentId.value.trim();
        await api(`/api/tickets/${encodeURIComponent(ticketId)}/assign`, {
          method: "PATCH",
          body: JSON.stringify(payload)
        });
        setNotice("Assignment saved.");
        await loadTicket(ticketId);
      } catch (error) {
        setNotice(error.message, true);
      }
    });
    row.append(teamId, agentId, save);
    container.append(label, hint, row);
  }

  $("#login-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const error = $("#login-error");
    error.textContent = "";
    try {
      const result = await fetch("/api/auth/login", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(Object.fromEntries(form.entries()))
      });
      const payload = await result.json();
      if (!result.ok) throw new Error(payload.detail || `Login failed (${result.status})`);
      state.token = payload.accessToken;
      state.role = decodeRole(state.token);
      state.tenantSlug = form.get("tenantSlug").trim().toLowerCase();
      const customerEmail = $("#ticket-form").elements.namedItem("customerEmail");
      customerEmail.readOnly = state.role === "CLIENT";
      if (state.role === "CLIENT") customerEmail.value = form.get("email");
      loginPanel.classList.add("hidden");
      workspace.classList.remove("hidden");
      $("#session").classList.remove("hidden");
      $("#whoami").textContent = `${form.get("email")} · ${state.role.toLowerCase()}`;
      document.querySelectorAll('[data-view="users"], [data-view="knowledge"], [data-view="integrations"], .admin-nav-caption, .admin-tabs')
        .forEach((item) => item.classList.toggle("hidden", state.role !== "ADMIN"));
      document.querySelector('[data-view="new-ticket"]').classList.toggle("hidden",
        !["CLIENT", "AGENT", "LEAD", "ADMIN"].includes(state.role));
      switchView("tickets");
    } catch (caught) {
      error.textContent = caught.message;
    }
  });

  document.querySelectorAll("[data-auth-panel]").forEach((button) => {
    button.addEventListener("click", () => showAuthPanel(button.dataset.authPanel));
  });

  $("#customer-signup-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    const workspaceSlug = form.get("workspaceSlug").trim();
    $("#customer-signup-error").textContent = "";
    $("#auth-notice").textContent = "";
    try {
      await publicApi(`/api/auth/signup/${encodeURIComponent(workspaceSlug)}`, {
        fullName: form.get("fullName"),
        email: form.get("email"),
        password: form.get("password")
      });
      $("#customer-signup-form").elements.namedItem("workspaceSlug")
        .addEventListener("input", (event) => {
          clearTimeout(state.workspaceSearchTimer);
          const query = event.currentTarget.value.trim();
          state.workspaceSearchTimer = setTimeout(() => searchWorkspaces(query), 250);
        });
      formElement.reset();
      showAuthSuccess("If the workspace details are valid, a verification email will be sent.");
    } catch (error) {
      $("#customer-signup-error").textContent = error.message;
    }
  });

  $("#resend-verification").addEventListener("click", async () => {
    const form = new FormData($("#customer-signup-form"));
    const workspaceSlug = form.get("workspaceSlug")?.trim();
    const email = form.get("email")?.trim();
    if (!workspaceSlug || !email) {
      $("#customer-signup-error").textContent = "Enter your workspace slug and email first.";
      return;
    }
    try {
      await publicApi("/api/auth/resend-verification", { tenantSlug: workspaceSlug, email });
      showAuthSuccess("If the account needs verification, a new email will be sent.");
    } catch (error) {
      $("#customer-signup-error").textContent = error.message;
    }
  });

  $("#company-signup-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const payload = Object.fromEntries(new FormData(formElement).entries());
    $("#company-signup-error").textContent = "";
    $("#auth-notice").textContent = "";
    try {
      await publicApi("/api/auth/signup/company", payload);
      formElement.reset();
      showAuthSuccess("Check your administrator email for a verification link. The workspace is created after verification.");
    } catch (error) {
      $("#company-signup-error").textContent = error.message;
    }
  });

  $("#resend-company-verification").addEventListener("click", async () => {
    const form = new FormData($("#company-signup-form"));
    const workspaceSlug = form.get("workspaceSlug")?.trim();
    const email = form.get("adminEmail")?.trim();
    if (!workspaceSlug || !email) {
      $("#company-signup-error").textContent = "Enter the workspace slug and administrator email first.";
      return;
    }
    try {
      const result = await publicApi("/api/auth/resend-company-verification", {
        tenantSlug: workspaceSlug,
        email
      });
      showAuthSuccess(result.message);
    } catch (error) {
      $("#company-signup-error").textContent = error.message;
    }
  });

  $("#forgot-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const payload = Object.fromEntries(new FormData(event.currentTarget).entries());
    $("#forgot-error").textContent = "";
    $("#forgot-message").textContent = "";
    try {
      const result = await publicApi("/api/auth/forgot-password", payload);
      $("#forgot-message").textContent = result.message;
    } catch (error) {
      $("#forgot-error").textContent = error.message;
    }
  });

  $("#password-action-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    const password = form.get("password");
    const error = $("#password-action-error");
    error.textContent = "";
    $("#password-action-message").textContent = "";
    if (password !== form.get("confirmPassword")) {
      error.textContent = "The passwords do not match.";
      return;
    }
    const token = getActionToken();
    if (!token) {
      error.textContent = "This link is missing its security token.";
      return;
    }
    try {
      const endpoint = state.passwordAction === "reset"
        ? "/api/auth/reset-password" : "/api/auth/accept-invitation";
      const result = await publicApi(endpoint, { token, password });
      $("#password-action-message").textContent = result.message;
      formElement.reset();
    } catch (caught) {
      error.textContent = caught.message;
    }
  });

  $("#verification-login").addEventListener("click", () => showAuthPanel("login-options"));

  $("#logout").addEventListener("click", signOut);
  document.querySelectorAll(".tab").forEach((tab) => {
    tab.addEventListener("click", () => switchView(tab.dataset.view));
  });
  $("#ticket-search").addEventListener("input", renderTicketList);
  $("#refresh-tickets").addEventListener("click", loadTickets);
  $("#refresh-users").addEventListener("click", loadUsers);
  $("#refresh-integrations").addEventListener("click", loadIntegrations);

  $("#ticket-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const payload = Object.fromEntries(new FormData(formElement).entries());
    if (!payload.customerRef) delete payload.customerRef;
    try {
      const result = await api("/api/tickets", { method: "POST", body: JSON.stringify(payload) });
      setNotice(`Ticket created: ${result.ticketId}`);
      formElement.reset();
      await loadTickets();
      if (result.ticketId) await loadTicket(result.ticketId);
      switchView("tickets");
    } catch (error) {
      setNotice(error.message, true);
    }
  });

  $("#user-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    try {
      const payload = Object.fromEntries(new FormData(formElement).entries());
      const user = await api("/api/admin/users", { method: "POST", body: JSON.stringify(payload) });
      setNotice(`Invitation sent to ${user.email} for ${user.role}.`);
      formElement.reset();
      await loadUsers();
    } catch (error) {
      setNotice(error.message, true);
    }
  });

  $("#integration-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const payload = Object.fromEntries(new FormData(formElement).entries());
    try {
      const integration = await api("/api/admin/integrations", {
        method: "POST",
        body: JSON.stringify(payload)
      });
      formElement.reset();
      showIntegrationSecret(integration);
      await loadIntegrations();
    } catch (error) {
      setNotice(error.message, true);
    }
  });

  $("#knowledge-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    const file = form.get("file");
    if (!(file instanceof File) || file.size === 0) {
      setNotice("Choose a non-empty PDF or Markdown file first.", true);
      return;
    }
    const upload = new FormData();
    upload.set("title", form.get("title"));
    upload.set("file", file);
    try {
      const response = await fetch("/api/knowledge/docs", {
        method: "POST",
        headers: { Authorization: `Bearer ${state.token}` },
        body: upload
      });
      let result = {};
      try {
        result = await response.json();
      } catch {
        if (response.ok) throw new Error("The server returned an invalid upload response.");
      }
      if (!response.ok) throw new Error(result.detail || `Upload failed (${response.status})`);
      setNotice(`Knowledge document indexed: ${result.title}`);
      formElement.reset();
    } catch (error) {
      setNotice(error.message, true);
    }
  });

  initializeAuthRoute();
})();

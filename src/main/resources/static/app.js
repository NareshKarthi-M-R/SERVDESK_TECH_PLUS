/**
 * SERVDESK TECH+ - SPRING BOOT + MYSQL REST API FRONTEND CONTROLLER
 * Preserves full UI, RBAC, Outage Storm Shield, Live SLA, Kanban, Attachments & CSAT
 */

(function () {
  'use strict';

  const ALLOWED_CORPORATE_DOMAIN = 'myserv.com';

  const state = {
    auth: {
      isLoggedIn: false,
      role: 'EMPLOYEE',
      user: {
        name: '',
        email: '',
        roleTitle: '',
        avatar: 'U',
        isVendor: false
      }
    },
    employees: [],
    tickets: [],
    permanentHistory: [],
    theme: 'light',
    activeView: 'table',
    searchQuery: '',
    statusFilter: 'all',
    priorityFilter: 'all',
    categoryFilter: 'all',
    activeQuickFilter: 'all',
    selectedTicketId: null,
    replyMode: 'customer',
    pendingAttachments: [], // { rawFile, name, size, type, isImage, dataUrl }
    activeCSATRating: 0,
    stormShieldDismissed: false
  };

  const STATUS_CONFIG = {
    open: { label: 'Open', class: 'badge-status-open' },
    progress: { label: 'In Progress', class: 'badge-status-progress' },
    review: { label: 'Under Review', class: 'badge-status-review' },
    resolved: { label: 'Resolved', class: 'badge-status-resolved' }
  };

  const PRIORITY_CONFIG = {
    low: { label: 'Low', class: 'badge-priority-low' },
    medium: { label: 'Medium', class: 'badge-priority-medium' },
    high: { label: 'High', class: 'badge-priority-high' },
    critical: { label: 'Critical', class: 'badge-priority-critical' }
  };

  let outageMatchDebounceTimer = null;

  // ==========================================================================
  // REST API HELPER
  // ==========================================================================
  async function apiFetch(url, options = {}) {
    const config = {
      credentials: 'same-origin',
      ...options
    };
    if (!(config.body instanceof FormData)) {
      config.headers = {
        'Content-Type': 'application/json',
        ...(options.headers || {})
      };
    }

    const response = await fetch(url, config);
    const contentType = response.headers.get('content-type') || '';
    let payload = null;
    if (contentType.includes('application/json')) {
      payload = await response.json();
    }

    if (!response.ok) {
      if (response.status === 401 && url !== '/api/auth/login' && url !== '/api/auth/vendor-login') {
        state.auth.isLoggedIn = false;
        checkAuthUI();
      }
      const errMsg = (payload && payload.error) ? payload.error : `Request failed (${response.status})`;
      throw new Error(errMsg);
    }

    return payload;
  }

  function computeDefaultPassword(email) {
    if (!email) return '12345';
    const localPart = email.split('@')[0];
    return localPart.slice(0, 5).toLowerCase();
  }

  // ==========================================================================
  // LIVE SLA COUNTDOWN ENGINE
  // ==========================================================================
  function computeSlaTargetTime(ticket) {
    if (ticket.slaTargetTime) return ticket.slaTargetTime;
    const prioHours = { critical: 1, high: 4, medium: 24, low: 48 };
    const hours = prioHours[ticket.priority] || 24;
    return Date.now() + hours * 3600 * 1000;
  }

  function getLiveSLAInfo(ticket) {
    if (ticket.status === 'resolved') {
      return { text: 'Resolved', status: 'ok', urgent: false, chipClass: 'sla-ok' };
    }
    const target = ticket.slaTargetTime || computeSlaTargetTime(ticket);
    const remainingMs = target - Date.now();

    if (remainingMs <= 0) {
      const overSecs = Math.floor(Math.abs(remainingMs) / 1000);
      const hrs = Math.floor(overSecs / 3600);
      const mins = Math.floor((overSecs % 3600) / 60);
      const secs = overSecs % 60;
      const text = hrs > 0
        ? `+${hrs}h ${mins}m breached`
        : `+${mins}m ${secs < 10 ? '0' : ''}${secs}s breached`;
      return { text, status: 'breached', urgent: true, chipClass: 'sla-breached' };
    }

    const totalSecs = Math.floor(remainingMs / 1000);
    const hrs = Math.floor(totalSecs / 3600);
    const mins = Math.floor((totalSecs % 3600) / 60);
    const secs = totalSecs % 60;
    const isUrgent = remainingMs < 30 * 60 * 1000;

    const text = hrs > 0
      ? `${hrs}h ${mins}m left`
      : `${mins}m ${secs < 10 ? '0' : ''}${secs}s left`;

    const chipClass = isUrgent ? 'sla-urgent' : 'sla-ok';
    return { text, status: isUrgent ? 'warning' : 'ok', urgent: isUrgent, chipClass };
  }

  function startLiveSLATimer() {
    if (window.__servdesk_sla_timer) {
      clearInterval(window.__servdesk_sla_timer);
    }
    window.__servdesk_sla_timer = setInterval(() => {
      document.querySelectorAll('[data-ticket-sla]').forEach(el => {
        const id = el.getAttribute('data-ticket-sla');
        let ticket = state.tickets.find(t => t.id === id);
        if (!ticket) ticket = state.permanentHistory.find(t => t.id === id);
        if (!ticket) return;

        const info = getLiveSLAInfo(ticket);
        const textSpan = el.querySelector('.sla-text');
        if (textSpan && textSpan.textContent !== info.text) {
          textSpan.textContent = info.text;
        }
        el.className = `sla-chip sla-live ${info.chipClass}`;
        ticket.sla = info.text;
        ticket.slaStatus = info.status;
      });
    }, 1000);
  }

  // ==========================================================================
  // INITIALIZATION & WORKSPACE HYDRATION
  // ==========================================================================
  async function init() {
    loadTheme();
    applyTheme(state.theme);
    setupEventListeners();
    startLiveSLATimer();

    try {
      const sessionData = await apiFetch('/api/auth/me');
      if (sessionData && sessionData.authenticated && sessionData.user) {
        applyAuthenticatedUser(sessionData.user);
        await loadWorkspaceData();
      }
    } catch (err) {
      console.warn('Session check failed:', err.message);
    }
    checkAuthUI();
  }

  function loadTheme() {
    const savedTheme = localStorage.getItem('servdesk_theme');
    if (savedTheme) {
      state.theme = savedTheme;
    } else if (window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches) {
      state.theme = 'dark';
    }
  }

  function applyAuthenticatedUser(userDto) {
    state.auth.isLoggedIn = true;
    state.auth.role = userDto.role;
    state.auth.user = {
      name: userDto.name,
      email: userDto.email,
      roleTitle: userDto.roleTitle,
      avatar: userDto.avatar,
      isVendor: !!userDto.vendor
    };
  }

  async function loadWorkspaceData() {
    const requests = [
      apiFetch('/api/tickets'),
      apiFetch('/api/vault')
    ];

    if (state.auth.role !== 'EMPLOYEE') {
      requests.push(apiFetch('/api/employees'));
    }

    const results = await Promise.all(requests);
    state.tickets = results[0] || [];
    state.permanentHistory = results[1] || [];
    if (state.auth.role !== 'EMPLOYEE') {
      state.employees = results[2] || [];
    } else {
      state.employees = [];
    }
  }

  function applyTheme(theme) {
    state.theme = theme;
    document.documentElement.setAttribute('data-theme', theme);
    localStorage.setItem('servdesk_theme', theme);

    ['theme-btn-light', 'auth-theme-btn-light'].forEach(id => {
      const btn = document.getElementById(id);
      if (btn) btn.classList.toggle('active', theme === 'light');
    });

    ['theme-btn-dark', 'auth-theme-btn-dark'].forEach(id => {
      const btn = document.getElementById(id);
      if (btn) btn.classList.toggle('active', theme === 'dark');
    });
  }

  function isCorporateEmail(email) {
    if (!email || !email.includes('@')) return false;
    const domain = email.split('@')[1].toLowerCase();
    return domain === ALLOWED_CORPORATE_DOMAIN;
  }

  function togglePasswordVisibility(inputId) {
    const input = document.getElementById(inputId);
    if (!input) return;
    input.type = input.type === 'password' ? 'text' : 'password';
  }

  function prefillLogin(email, password) {
    const emailInput = document.getElementById('login-email');
    const pwdInput = document.getElementById('login-password');
    if (emailInput) emailInput.value = email;
    if (pwdInput) pwdInput.value = password;
  }

  // ==========================================================================
  // AUTHENTICATION HANDLERS (SPRING SECURITY + MYSQL)
  // ==========================================================================
  async function handleLogin(e) {
    if (e) e.preventDefault();
    const email = document.getElementById('login-email').value.trim();
    const password = document.getElementById('login-password').value;

    if (!email || !password) {
      alert('Please provide both corporate email and confidential password.');
      return;
    }

    if (!isCorporateEmail(email)) {
      alert(`Access Denied: Only corporate accounts ending with @${ALLOWED_CORPORATE_DOMAIN} are authorized.`);
      return;
    }

    try {
      const userDto = await apiFetch('/api/auth/login', {
        method: 'POST',
        body: JSON.stringify({ email, password })
      });
      applyAuthenticatedUser(userDto);
      await loadWorkspaceData();
      closeModals();
      checkAuthUI();
      showToast(`Authenticated as ${userDto.name} (${userDto.role})`);
    } catch (err) {
      alert(err.message);
    }
  }

  async function handleVendorLogin(e) {
    if (e) e.preventDefault();
    const email = document.getElementById('vendor-email').value.trim();
    const password = document.getElementById('vendor-password').value;
    const totpInputs = document.querySelectorAll('#vendor-login-modal .totp-digit-input');
    const totpCode = Array.from(totpInputs).map(i => i.value.trim()).join('');

    try {
      const userDto = await apiFetch('/api/auth/vendor-login', {
        method: 'POST',
        body: JSON.stringify({ email, password, totpCode })
      });
      applyAuthenticatedUser(userDto);
      await loadWorkspaceData();
      closeModals();
      checkAuthUI();
      showToast(`Authenticated as ${userDto.name} (${userDto.role})`);
    } catch (err) {
      alert(err.message);
    }
  }

  function totpNext(el, event) {
    if (event.key === 'Backspace') {
      if (el.previousElementSibling) el.previousElementSibling.focus();
    } else if (el.value.length >= 1) {
      if (el.nextElementSibling) el.nextElementSibling.focus();
    }
  }

  function updateGeneratedPasswordPreview(email) {
    const previewEl = document.getElementById('new-emp-pwd-preview');
    if (!previewEl) return;
    if (!email || !email.includes('@')) {
      previewEl.textContent = 'first 5 letters of email';
      return;
    }
    const pwd = computeDefaultPassword(email);
    previewEl.textContent = pwd || 'first 5 letters';
  }

  async function handleAddEmployee(e) {
    e.preventDefault();
    const name = document.getElementById('new-emp-name').value.trim();
    const email = document.getElementById('new-emp-email').value.trim();
    const role = document.getElementById('new-emp-role').value;
    const dept = document.getElementById('new-emp-dept').value;

    if (!name || !email) return;

    if (!isCorporateEmail(email)) {
      alert(`Error: Email must belong to the corporate domain @${ALLOWED_CORPORATE_DOMAIN}.`);
      return;
    }

    try {
      const res = await apiFetch('/api/employees', {
        method: 'POST',
        body: JSON.stringify({ name, email, role, dept })
      });
      state.employees.push(res.employee);
      closeModals();
      renderEmployees();
      renderAssigneeDropdown();
      showToast(`Provisioned ${res.employee.name} with initial password: "${res.initialPassword}"`);
      document.getElementById('add-employee-form').reset();
    } catch (err) {
      alert(err.message);
    }
  }

  async function deleteEmployee(email) {
    if (email.toLowerCase() === state.auth.user.email.toLowerCase()) {
      alert('Cannot delete your own active administrative account.');
      return;
    }

    if (!confirm(`Remove employee ${email} from corporate directory?`)) return;

    try {
      await apiFetch(`/api/employees?email=${encodeURIComponent(email)}`, {
        method: 'DELETE'
      });
      state.employees = state.employees.filter(e => e.email.toLowerCase() !== email.toLowerCase());
      renderEmployees();
      renderAssigneeDropdown();
      showToast('Employee removed');
    } catch (err) {
      alert(err.message);
    }
  }

  async function handleUpdateProfile(e) {
    e.preventDefault();
    const isAdmin = state.auth.role === 'ADMIN';
    const newName = (document.getElementById('profile-display-name').value || '').trim();
    const currPwd = (document.getElementById('curr-pwd').value || '').trim();
    const newPwd = (document.getElementById('new-pwd').value || '').trim();
    const confirmNewPwd = (document.getElementById('confirm-new-pwd').value || '').trim();

    if (!isAdmin) {
      if (!currPwd || !newPwd || !confirmNewPwd) {
        alert('Please fill out all password fields to update your confidential password.');
        return;
      }
      if (newPwd !== confirmNewPwd) {
        alert('New Password and Confirmation do not match.');
        return;
      }
      if (newPwd.length < 4) {
        alert('New password must be at least 4 characters long.');
        return;
      }
    } else {
      if (!newName) {
        alert('Admin Display Name cannot be empty.');
        return;
      }
      if (newPwd || currPwd || confirmNewPwd) {
        if (!currPwd || !newPwd) {
          alert('Please enter both current and new password to authorize password change.');
          return;
        }
        if (newPwd !== confirmNewPwd) {
          alert('New Password and Confirmation do not match.');
          return;
        }
        if (newPwd.length < 4) {
          alert('New password must be at least 4 characters long.');
          return;
        }
      }
    }

    try {
      const updatedUser = await apiFetch('/api/auth/profile', {
        method: 'PUT',
        body: JSON.stringify({
          name: newName,
          currentPassword: currPwd,
          newPassword: newPwd
        })
      });
      applyAuthenticatedUser(updatedUser);
      if (state.auth.role !== 'EMPLOYEE') {
        state.employees = await apiFetch('/api/employees');
      }
      closeModals();
      checkAuthUI();
      showToast(newPwd ? 'Profile and confidential password updated!' : `Display name updated to "${updatedUser.name}"!`);
    } catch (err) {
      alert(err.message);
    }
  }

  function handleChangePassword(e) {
    return handleUpdateProfile(e);
  }

  function openProfileSecurityModal() {
    const modal = document.getElementById('profile-security-modal');
    const emailEl = document.getElementById('security-modal-email');
    const nameInput = document.getElementById('profile-display-name');
    const nameLockIcon = document.getElementById('profile-name-lock-icon');
    const roleBadgePill = document.getElementById('profile-role-badge-pill');
    const nameHint = document.getElementById('profile-name-hint');
    const pwdTitle = document.getElementById('profile-pwd-section-title');
    const pwdHint = document.getElementById('profile-pwd-section-hint');
    const currStar = document.getElementById('curr-pwd-required-star');
    const newStar = document.getElementById('new-pwd-required-star');
    const confirmStar = document.getElementById('confirm-pwd-required-star');
    const submitBtn = document.getElementById('profile-submit-btn');

    const currPwd = document.getElementById('curr-pwd');
    const newPwd = document.getElementById('new-pwd');
    const confirmNewPwd = document.getElementById('confirm-new-pwd');

    const isAdmin = state.auth.role === 'ADMIN';

    if (emailEl) emailEl.textContent = `${state.auth.user.name} (${state.auth.user.email})`;
    if (nameInput) nameInput.value = state.auth.user.name || '';
    if (currPwd) currPwd.value = '';
    if (newPwd) newPwd.value = '';
    if (confirmNewPwd) confirmNewPwd.value = '';

    if (isAdmin) {
      if (nameInput) {
        nameInput.disabled = false;
        nameInput.readOnly = false;
        nameInput.style.paddingRight = '12px';
      }
      if (nameLockIcon) nameLockIcon.style.display = 'none';
      if (roleBadgePill) {
        roleBadgePill.textContent = 'ADMIN PRIVILEGE';
        roleBadgePill.style.display = 'inline-block';
        roleBadgePill.style.background = 'rgba(217, 119, 6, 0.15)';
        roleBadgePill.style.color = '#d97706';
      }
      if (nameHint) nameHint.innerHTML = '<span style="color:var(--primary); font-weight:600;">✓ Admin Privilege:</span> You can edit your corporate display name.';
      if (pwdTitle) pwdTitle.textContent = 'Change Password (Optional)';
      if (pwdHint) pwdHint.textContent = 'Leave password fields blank if you only wish to change your name.';
      if (currStar) currStar.style.display = 'none';
      if (newStar) newStar.style.display = 'none';
      if (confirmStar) confirmStar.style.display = 'none';
      if (submitBtn) submitBtn.textContent = 'Save Profile Changes';
      if (nameInput) setTimeout(() => nameInput.focus(), 50);
    } else {
      if (nameInput) {
        nameInput.disabled = true;
        nameInput.readOnly = true;
        nameInput.style.paddingRight = '32px';
      }
      if (nameLockIcon) nameLockIcon.style.display = 'block';
      if (roleBadgePill) {
        roleBadgePill.textContent = 'LOCKED • ADMIN MANAGED';
        roleBadgePill.style.display = 'inline-block';
        roleBadgePill.style.background = 'rgba(100, 116, 139, 0.15)';
        roleBadgePill.style.color = 'var(--text-tertiary)';
      }
      if (nameHint) nameHint.innerHTML = '🔒 <em>Employee names are provisioned & managed by the Administrator. Only password changes are permitted here.</em>';
      if (pwdTitle) pwdTitle.textContent = 'Change Confidential Password';
      if (pwdHint) pwdHint.textContent = 'Enter your current password and create a new secure password.';
      if (currStar) currStar.style.display = 'inline';
      if (newStar) newStar.style.display = 'inline';
      if (confirmStar) confirmStar.style.display = 'inline';
      if (submitBtn) submitBtn.textContent = 'Update Confidential Password';
      if (currPwd) setTimeout(() => currPwd.focus(), 50);
    }

    if (modal) modal.classList.add('open');
  }

  function openAddEmployeeModal() {
    const modal = document.getElementById('add-employee-modal');
    if (modal) modal.classList.add('open');
    updateGeneratedPasswordPreview('');
    const nameInput = document.getElementById('new-emp-name');
    if (nameInput) nameInput.focus();
  }

  function openVendorLogin() {
    const modal = document.getElementById('vendor-login-modal');
    if (modal) modal.classList.add('open');
  }

  function closeModals() {
    document.querySelectorAll('.modal-backdrop').forEach(m => m.classList.remove('open'));
  }

  async function logout() {
    try {
      await apiFetch('/api/auth/logout', { method: 'POST' });
    } catch (_) {}
    state.auth.isLoggedIn = false;
    state.tickets = [];
    state.permanentHistory = [];
    state.employees = [];
    checkAuthUI();
    showToast('Signed out of corporate session');
  }

  // ==========================================================================
  // RBAC UI & RENDERING
  // ==========================================================================
  function checkAuthUI() {
    const authView = document.getElementById('auth-view');
    const appView = document.getElementById('app-view');

    if (!state.auth.isLoggedIn) {
      if (authView) authView.style.display = 'flex';
      if (appView) appView.style.display = 'none';
      return;
    }

    if (authView) authView.style.display = 'none';
    if (appView) appView.style.display = 'flex';

    const nameEl = document.getElementById('user-display-name');
    const roleEl = document.getElementById('user-display-role');
    const avatarEl = document.getElementById('user-avatar-badge');
    const badgeEl = document.getElementById('sidebar-role-badge');
    const titleEl = document.getElementById('page-view-title');
    const subTitleEl = document.getElementById('page-view-subtitle');

    if (nameEl) nameEl.textContent = state.auth.user.name;
    if (roleEl) roleEl.textContent = state.auth.user.roleTitle;
    if (avatarEl) avatarEl.childNodes[0].nodeValue = state.auth.user.avatar + ' ';

    const kanbanNav = document.getElementById('nav-kanban-item');
    const analyticsNav = document.getElementById('nav-analytics-item');
    const employeesNav = document.getElementById('nav-employees-item');
    const ticketsLabel = document.getElementById('nav-tickets-label');
    const segKanbanBtn = document.getElementById('seg-kanban-btn');
    const segDashboardBtn = document.getElementById('seg-dashboard-btn');
    const segEmployeesBtn = document.getElementById('seg-employees-btn');
    const addEmpBtn = document.getElementById('btn-add-employee-trigger');
    const clearQueueBtn = document.getElementById('btn-clear-queue');

    if (state.auth.role === 'EMPLOYEE') {
      if (badgeEl) badgeEl.textContent = 'Corporate Employee';
      if (titleEl) titleEl.textContent = 'My Corporate Helpdesk Requests';
      if (subTitleEl) subTitleEl.textContent = 'Submit IT requests, communicate with support agents, and monitor resolutions.';
      if (kanbanNav) kanbanNav.style.display = 'none';
      if (analyticsNav) analyticsNav.style.display = 'none';
      if (employeesNav) employeesNav.style.display = 'none';
      if (segKanbanBtn) segKanbanBtn.style.display = 'none';
      if (segDashboardBtn) segDashboardBtn.style.display = 'none';
      if (segEmployeesBtn) segEmployeesBtn.style.display = 'none';
      if (addEmpBtn) addEmpBtn.style.display = 'none';
      if (clearQueueBtn) clearQueueBtn.style.display = 'none';
      if (ticketsLabel) ticketsLabel.textContent = 'My Active Requests';
      if (['kanban', 'dashboard', 'employees'].includes(state.activeView)) {
        state.activeView = 'table';
      }
    } else if (state.auth.role === 'ADMIN') {
      if (badgeEl) badgeEl.textContent = 'Enterprise Admin';
      if (titleEl) titleEl.textContent = 'ServDesk Tech+ Governance';
      if (subTitleEl) subTitleEl.textContent = 'Full access to corporate ticket queues, staff provisioning, and MySQL audit vault.';
      if (kanbanNav) kanbanNav.style.display = 'flex';
      if (analyticsNav) analyticsNav.style.display = 'flex';
      if (employeesNav) employeesNav.style.display = 'flex';
      if (segKanbanBtn) segKanbanBtn.style.display = 'flex';
      if (segDashboardBtn) segDashboardBtn.style.display = 'flex';
      if (segEmployeesBtn) segEmployeesBtn.style.display = 'flex';
      if (addEmpBtn) addEmpBtn.style.display = 'inline-flex';
      if (clearQueueBtn) clearQueueBtn.style.display = 'inline-flex';
      if (ticketsLabel) ticketsLabel.textContent = 'All Active Tickets';
    } else {
      if (badgeEl) badgeEl.textContent = state.auth.user.isVendor ? 'External Vendor' : 'IT Support Tier';
      if (titleEl) titleEl.textContent = 'Support Queue & Incident Triage';
      if (subTitleEl) subTitleEl.textContent = 'Triage, assign, and resolve corporate support tickets.';
      if (kanbanNav) kanbanNav.style.display = 'flex';
      if (analyticsNav) analyticsNav.style.display = 'flex';
      if (employeesNav) employeesNav.style.display = 'flex';
      if (segKanbanBtn) segKanbanBtn.style.display = 'flex';
      if (segDashboardBtn) segDashboardBtn.style.display = 'flex';
      if (segEmployeesBtn) segEmployeesBtn.style.display = 'flex';
      if (addEmpBtn) addEmpBtn.style.display = 'inline-flex';
      if (clearQueueBtn) clearQueueBtn.style.display = 'inline-flex';
      if (ticketsLabel) ticketsLabel.textContent = 'Assigned Queues';
    }

    render();
    renderEmployees();
    renderAssigneeDropdown();
  }

  function getFilteredTickets() {
    return state.tickets.filter(ticket => {
      if (state.auth.role === 'EMPLOYEE') {
        const userEmail = state.auth.user.email.toLowerCase();
        const isRequester = ticket.requester && ticket.requester.email && ticket.requester.email.toLowerCase() === userEmail;
        const isSubscribed = ticket.affectedUsers && ticket.affectedUsers.some(e => e.toLowerCase() === userEmail);
        if (!isRequester && !isSubscribed) return false;
      }

      if (state.searchQuery) {
        const q = state.searchQuery.toLowerCase();
        const matchesId = ticket.id.toLowerCase().includes(q);
        const matchesTitle = ticket.title.toLowerCase().includes(q);
        const matchesRequester = ticket.requester && ticket.requester.name.toLowerCase().includes(q);
        const matchesTag = ticket.tags && ticket.tags.some(t => t.toLowerCase().includes(q));
        if (!matchesId && !matchesTitle && !matchesRequester && !matchesTag) return false;
      }

      if (state.statusFilter !== 'all' && ticket.status !== state.statusFilter) return false;
      if (state.priorityFilter !== 'all' && ticket.priority !== state.priorityFilter) return false;
      if (state.categoryFilter !== 'all' && ticket.category !== state.categoryFilter) return false;

      if (state.activeQuickFilter === 'urgent') {
        if (ticket.priority !== 'critical' && ticket.priority !== 'high' && ticket.slaStatus !== 'warning' && ticket.slaStatus !== 'breached') return false;
      } else if (state.activeQuickFilter === 'assigned_me') {
        if (!ticket.assignee || ticket.assignee.name !== state.auth.user.name) return false;
      }

      return true;
    });
  }

  function render() {
    renderCounts();
    renderStats();
    renderLiveOutageBanner();

    const sections = {
      table: document.getElementById('table-view-section'),
      kanban: document.getElementById('kanban-view-section'),
      dashboard: document.getElementById('dashboard-view-section'),
      history: document.getElementById('history-view-section'),
      employees: document.getElementById('employees-view-section')
    };

    Object.keys(sections).forEach(k => {
      if (sections[k]) sections[k].style.display = 'none';
    });

    if (state.activeView === 'table') {
      if (sections.table) sections.table.style.display = 'block';
      renderTable();
    } else if (state.activeView === 'kanban') {
      if (sections.kanban) sections.kanban.style.display = 'grid';
      renderKanban();
    } else if (state.activeView === 'dashboard') {
      if (sections.dashboard) sections.dashboard.style.display = 'block';
      renderDashboard();
    } else if (state.activeView === 'history') {
      if (sections.history) sections.history.style.display = 'block';
      renderPermanentHistory();
    } else if (state.activeView === 'employees') {
      if (sections.employees) sections.employees.style.display = 'block';
      renderEmployees();
    }
  }

  function renderCounts() {
    const totalCount = state.tickets.length;
    const urgentCount = state.tickets.filter(t => t.priority === 'critical' || t.slaStatus === 'breached').length;

    const totalBadge = document.getElementById('sidebar-total-badge');
    if (totalBadge) totalBadge.textContent = totalCount;

    const urgentBadge = document.getElementById('sidebar-urgent-badge');
    if (urgentBadge) urgentBadge.textContent = urgentCount;

    const historyBadge = document.getElementById('sidebar-history-count');
    if (historyBadge) historyBadge.textContent = state.permanentHistory.length;

    const vaultTotalStat = document.getElementById('stat-vault-total');
    if (vaultTotalStat) vaultTotalStat.textContent = state.permanentHistory.length;
  }

  function renderStats() {
    const total = state.tickets.length;
    const open = state.tickets.filter(t => t.status === 'open').length;
    const inProgress = state.tickets.filter(t => t.status === 'progress').length;

    const statTotalEl = document.getElementById('stat-total-tickets');
    const statOpenEl = document.getElementById('stat-open-tickets');
    const statProgressEl = document.getElementById('stat-progress-tickets');

    if (statTotalEl) statTotalEl.textContent = total;
    if (statOpenEl) statOpenEl.textContent = open;
    if (statProgressEl) statProgressEl.textContent = inProgress;
  }

  function renderLiveOutageBanner() {
    const banner = document.getElementById('live-outage-banner');
    if (!banner) return;

    const activeOutage = state.tickets.find(t => t.status !== 'resolved' && ((t.blastRadius && t.blastRadius >= 2) || t.priority === 'critical'));

    if (!activeOutage) {
      banner.style.display = 'none';
      banner.innerHTML = '';
      return;
    }

    const blastCount = activeOutage.blastRadius || (activeOutage.affectedUsers ? activeOutage.affectedUsers.length : 1);
    const statusMeta = STATUS_CONFIG[activeOutage.status] || STATUS_CONFIG.progress;

    banner.innerHTML = `
      <div class="live-outage-left">
        <div class="outage-alert-pulse"></div>
        <div>
          <div class="outage-title-text">
            <span>⚡ ACTIVE OUTAGE CLUSTERING: ${escapeHtml(activeOutage.id)} — ${escapeHtml(activeOutage.title)}</span>
            <span class="blast-radius-counter-pill">👥 ${blastCount} Impacted Colleagues</span>
            <span class="badge ${statusMeta.class}" style="font-size:11px; padding:2px 7px;">${statusMeta.label}</span>
          </div>
          <div class="outage-desc-text">
            Support engineering is actively resolving root cause. Duplicate employee tickets are pre-emptively clustered to protect MTTR velocity.
          </div>
        </div>
      </div>
      <button class="btn btn-secondary" onclick="window.TicketingApp.openTicketDrawer('${activeOutage.id}')" style="padding:6px 14px; font-size:12px; white-space:nowrap; background:var(--bg-surface);">
        <span>View Incident & Blast Radius →</span>
      </button>
    `;
    banner.style.display = 'flex';
  }

  function renderTable() {
    const tbody = document.getElementById('tickets-table-body');
    if (!tbody) return;

    const filtered = getFilteredTickets();

    if (filtered.length === 0) {
      tbody.innerHTML = `
        <tr>
          <td colspan="7" style="text-align: center; padding: 60px 20px; color: var(--text-secondary);">
            <div style="width: 48px; height: 48px; margin: 0 auto 14px; border-radius: 50%; background: var(--primary-light); color: var(--primary); display: flex; align-items: center; justify-content: center;">
              <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path><polyline points="14 2 14 8 20 8"></polyline><line x1="12" y1="18" x2="12" y2="12"></line><line x1="9" y1="15" x2="15" y2="15"></line></svg>
            </div>
            <h3 style="font-size: 16px; font-weight: 700; color: var(--text-primary); margin-bottom: 6px;">No Active Queue Requests</h3>
            <p style="font-size: 13px; color: var(--text-tertiary); max-width: 380px; margin: 0 auto 18px;">Click New Ticket to submit a request. All past requests remain archived in the MySQL History Vault.</p>
            <button class="btn btn-primary" onclick="window.TicketingApp.openCreateModal()" style="margin: 0 auto;">
              <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><line x1="12" y1="5" x2="12" y2="19"></line><line x1="5" y1="12" x2="19" y2="12"></line></svg>
              <span>Create Support Ticket</span>
            </button>
          </td>
        </tr>
      `;
      return;
    }

    tbody.innerHTML = filtered.map(ticket => {
      const statusMeta = STATUS_CONFIG[ticket.status] || STATUS_CONFIG.open;
      const priorityMeta = PRIORITY_CONFIG[ticket.priority] || PRIORITY_CONFIG.medium;
      const slaInfo = getLiveSLAInfo(ticket);
      const tagSpans = (ticket.tags || []).slice(0, 2).map(tag => `<span class="tag-badge">${escapeHtml(tag)}</span>`).join('');
      const blastRadiusBadge = (ticket.blastRadius && ticket.blastRadius > 1)
        ? `<span class="blast-radius-badge ${ticket.blastRadius >= 5 ? 'high-blast' : ''}">👥 +${ticket.blastRadius} Affected</span>`
        : '';
      const attBadge = (ticket.attachments && ticket.attachments.length > 0)
        ? `<span class="tag-badge" title="${ticket.attachments.length} diagnostic attachment(s)" style="background:var(--bg-surface-hover); color:var(--text-secondary);"><svg width="10" height="10" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" style="vertical-align:-1px; margin-right:3px;"><path d="M21.44 11.05l-9.19 9.19a6 6 0 0 1-8.49-8.49l9.19-9.19a4 4 0 0 1 5.66 5.66l-9.2 9.19a2 2 0 0 1-2.83-2.83l8.49-8.48"></path></svg>${ticket.attachments.length}</span>`
        : '';
      const csatBadge = (ticket.csat && ticket.csat.score)
        ? `<span class="tag-badge" style="background:rgba(245, 158, 11, 0.15); color:#D97706; font-weight:600;">★ ${ticket.csat.score}.0</span>`
        : '';

      return `
        <tr onclick="window.TicketingApp.openTicketDrawer('${ticket.id}')">
          <td><span class="ticket-key">${ticket.id}</span></td>
          <td>
            <div class="ticket-title-cell">
              <span class="ticket-title-text" title="${escapeHtml(ticket.title)}">${escapeHtml(ticket.title)}</span>
              <div class="ticket-tags">
                <span class="tag-badge" style="background: var(--primary-muted); color: var(--primary); font-weight: 600;">${escapeHtml(ticket.category || 'General')}</span>
                ${blastRadiusBadge}
                ${attBadge}
                ${csatBadge}
                ${tagSpans}
              </div>
            </div>
          </td>
          <td>
            <span class="badge ${statusMeta.class}">
              <span class="badge-dot"></span>
              ${statusMeta.label}
            </span>
          </td>
          <td>
            <span class="badge ${priorityMeta.class}">
              ${priorityMeta.label}
            </span>
          </td>
          <td>
            <div class="assignee-cell">
              <div class="small-avatar">${ticket.assignee ? ticket.assignee.avatar : 'UN'}</div>
              <span style="font-weight: 500;">${ticket.assignee ? escapeHtml(ticket.assignee.name) : '<em style="color:var(--text-tertiary);">Unassigned</em>'}</span>
            </div>
          </td>
          <td>
            <span class="sla-chip sla-live ${slaInfo.chipClass}" data-ticket-sla="${ticket.id}">
              <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"></circle><polyline points="12 6 12 12 16 14"></polyline></svg>
              <span class="sla-text">${escapeHtml(slaInfo.text)}</span>
            </span>
          </td>
          <td style="font-size: 12px; color: var(--text-tertiary);">${escapeHtml(ticket.updatedAt)}</td>
        </tr>
      `;
    }).join('');
  }

  function renderPermanentHistory() {
    const tbody = document.getElementById('history-table-body');
    const titleEl = document.getElementById('history-section-title');
    const subTitleEl = document.getElementById('history-section-subtitle');

    if (state.auth.role === 'ADMIN') {
      if (titleEl) titleEl.textContent = 'Enterprise Permanent Audit History (All Corporate Data)';
      if (subTitleEl) subTitleEl.textContent = 'Showing full historical records of all tickets, changes, agent resolutions, and archived data.';
    } else if (state.auth.role === 'EMPLOYEE') {
      if (titleEl) titleEl.textContent = 'My Personal Request History (Permanent Storage)';
      if (subTitleEl) subTitleEl.textContent = 'Showing all past and present service requests submitted by your corporate account.';
    } else {
      if (titleEl) titleEl.textContent = 'My Service Delivery History (Permanent Records)';
      if (subTitleEl) subTitleEl.textContent = 'Showing all corporate tickets assigned, handled, and resolved by you.';
    }

    if (!tbody) return;

    const historyData = state.permanentHistory;

    if (historyData.length === 0) {
      tbody.innerHTML = `
        <tr>
          <td colspan="7" style="text-align: center; padding: 50px 20px; color: var(--text-tertiary);">
            <div style="font-size: 15px; font-weight: 600; color: var(--text-primary); margin-bottom: 4px;">No Permanent History Records Yet</div>
            <p style="font-size: 12.5px;">All future tickets and actions will be permanently saved here.</p>
          </td>
        </tr>
      `;
      return;
    }

    tbody.innerHTML = historyData.map(record => {
      const statusMeta = STATUS_CONFIG[record.status] || STATUS_CONFIG.open;
      const priorityMeta = PRIORITY_CONFIG[record.priority] || PRIORITY_CONFIG.medium;

      return `
        <tr onclick="window.TicketingApp.openTicketDrawer('${record.id}')">
          <td><span class="ticket-key">${record.id}</span></td>
          <td>
            <div class="ticket-title-cell">
              <span class="ticket-title-text">${escapeHtml(record.title)}</span>
              <span style="font-size: 11px; color: var(--text-tertiary);">${escapeHtml(record.category || 'General')}</span>
            </div>
          </td>
          <td>
            <span style="font-size: 12.5px; font-weight: 500;">${escapeHtml(record.requester.name)}</span>
          </td>
          <td>
            <div class="assignee-cell">
              <div class="small-avatar">${record.assignee ? record.assignee.avatar : '—'}</div>
              <span style="font-size: 12px;">${record.assignee ? escapeHtml(record.assignee.name) : '<em style="color:var(--text-tertiary);">Unassigned</em>'}</span>
            </div>
          </td>
          <td>
            <span class="badge ${statusMeta.class}">${statusMeta.label}</span>
          </td>
          <td>
            <span class="badge ${priorityMeta.class}">${priorityMeta.label}</span>
          </td>
          <td style="font-family: var(--font-mono); font-size: 11.5px; color: var(--text-tertiary);">
            ${escapeHtml(record.archivedAt || record.createdAt)}
          </td>
        </tr>
      `;
    }).join('');
  }

  function renderKanban() {
    const columns = {
      open: document.getElementById('kanban-col-open-cards'),
      progress: document.getElementById('kanban-col-progress-cards'),
      review: document.getElementById('kanban-col-review-cards'),
      resolved: document.getElementById('kanban-col-resolved-cards')
    };

    const counts = {
      open: document.getElementById('kanban-col-open-count'),
      progress: document.getElementById('kanban-col-progress-count'),
      review: document.getElementById('kanban-col-review-count'),
      resolved: document.getElementById('kanban-col-resolved-count')
    };

    const canDrag = state.auth.role !== 'EMPLOYEE';

    Object.keys(columns).forEach(k => {
      const colEl = columns[k];
      if (!colEl) return;
      colEl.innerHTML = '';
      if (counts[k]) counts[k].textContent = '0';

      if (canDrag) {
        colEl.ondragover = (e) => {
          e.preventDefault();
          e.dataTransfer.dropEffect = 'move';
          colEl.classList.add('drag-target-active');
        };
        colEl.ondragleave = () => {
          colEl.classList.remove('drag-target-active');
        };
        colEl.ondrop = (e) => {
          e.preventDefault();
          colEl.classList.remove('drag-target-active');
          const droppedId = e.dataTransfer.getData('text/plain');
          if (droppedId) {
            handleKanbanDrop(droppedId, k);
          }
        };
      }
    });

    const filtered = getFilteredTickets();
    const colCounters = { open: 0, progress: 0, review: 0, resolved: 0 };

    filtered.forEach(ticket => {
      const col = columns[ticket.status] || columns.open;
      colCounters[ticket.status] = (colCounters[ticket.status] || 0) + 1;

      const priorityMeta = PRIORITY_CONFIG[ticket.priority] || PRIORITY_CONFIG.medium;
      const slaInfo = getLiveSLAInfo(ticket);
      const attBadge = (ticket.attachments && ticket.attachments.length > 0)
        ? `<span class="tag-badge" title="${ticket.attachments.length} attachment(s)"><svg width="10" height="10" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" style="vertical-align:-1px; margin-right:2px;"><path d="M21.44 11.05l-9.19 9.19a6 6 0 0 1-8.49-8.49l9.19-9.19a4 4 0 0 1 5.66 5.66l-9.2 9.19a2 2 0 0 1-2.83-2.83l8.49-8.48"></path></svg>${ticket.attachments.length}</span>`
        : '';
      const csatBadge = (ticket.csat && ticket.csat.score)
        ? `<span class="tag-badge" style="background:rgba(245, 158, 11, 0.15); color:#D97706; font-weight:600;">★ ${ticket.csat.score}.0</span>`
        : '';

      const card = document.createElement('div');
      card.className = 'kanban-card';
      card.onclick = () => window.TicketingApp.openTicketDrawer(ticket.id);

      if (canDrag) {
        card.setAttribute('draggable', 'true');
        card.ondragstart = (e) => {
          e.dataTransfer.setData('text/plain', ticket.id);
          card.classList.add('is-dragging');
        };
        card.ondragend = () => {
          card.classList.remove('is-dragging');
        };
      }

      card.innerHTML = `
        <div class="kanban-card-top">
          <span class="ticket-key">${ticket.id}</span>
          <span class="badge ${priorityMeta.class}" style="font-size: 10.5px; padding: 2px 8px;">${priorityMeta.label}</span>
        </div>
        <div class="kanban-card-title">${escapeHtml(ticket.title)}</div>
        <div class="ticket-tags">
          <span class="tag-badge">${escapeHtml(ticket.category)}</span>
          ${(ticket.blastRadius && ticket.blastRadius > 1) ? `<span class="blast-radius-badge ${ticket.blastRadius >= 5 ? 'high-blast' : ''}">👥 +${ticket.blastRadius} Affected</span>` : ''}
          ${attBadge}
          ${csatBadge}
        </div>
        <div class="kanban-card-footer">
          <div class="assignee-cell">
            <div class="small-avatar" style="width: 22px; height: 22px; font-size: 10px;">${ticket.assignee ? ticket.assignee.avatar : '—'}</div>
            <span style="font-size: 11.5px;">${ticket.assignee ? escapeHtml(ticket.assignee.name.split(' ')[0]) : 'Unassigned'}</span>
          </div>
          <span class="sla-chip sla-live ${slaInfo.chipClass}" data-ticket-sla="${ticket.id}" style="font-size: 10.5px;">
            <span class="sla-text">${escapeHtml(slaInfo.text)}</span>
          </span>
        </div>
      `;
      col.appendChild(card);
    });

    Object.keys(counts).forEach(k => {
      const c = colCounters[k] || 0;
      if (counts[k]) counts[k].textContent = c;
      if (c === 0 && columns[k]) {
        columns[k].innerHTML = `<div style="text-align:center; padding:32px 10px; color:var(--text-tertiary); font-size:12px;">No tickets</div>`;
      }
    });
  }

  async function handleKanbanDrop(ticketId, newStatus) {
    if (state.auth.role === 'EMPLOYEE') {
      showToast('Permission Denied: Corporate employees cannot alter triage status.');
      return;
    }

    const existing = state.tickets.find(t => t.id === ticketId) || state.permanentHistory.find(t => t.id === ticketId);
    if (!existing || existing.status === newStatus) return;

    try {
      const updated = await apiFetch(`/api/tickets/${encodeURIComponent(ticketId)}/status`, {
        method: 'PATCH',
        body: JSON.stringify({ status: newStatus })
      });
      await loadWorkspaceData();
      render();
      if (newStatus === 'resolved' && updated.blastRadius > 1) {
        showToast(`Broadcast resolution dispatched to all ${updated.blastRadius} impacted colleagues!`);
      } else if (newStatus === 'resolved') {
        showToast(`Moved ${ticketId} to Resolved`);
      } else {
        showToast(`Moved ${ticketId} → ${STATUS_CONFIG[newStatus].label}`);
      }
    } catch (err) {
      alert(err.message);
    }
  }

  function renderDashboard() {
    const total = state.tickets.length;
    const openCount = state.tickets.filter(t => t.status === 'open').length;
    const progressCount = state.tickets.filter(t => t.status === 'progress').length;
    const reviewCount = state.tickets.filter(t => t.status === 'review').length;
    const resolvedCount = state.tickets.filter(t => t.status === 'resolved').length;
    const maxCount = Math.max(total, 1);

    const openBar = document.getElementById('dash-bar-open');
    const progressBar = document.getElementById('dash-bar-progress');
    const reviewBar = document.getElementById('dash-bar-review');
    const resolvedBar = document.getElementById('dash-bar-resolved');

    if (openBar) {
      openBar.style.height = total === 0 ? '10px' : `${Math.round((openCount / maxCount) * 180) + 20}px`;
      openBar.querySelector('.chart-bar-val').textContent = openCount;
    }
    if (progressBar) {
      progressBar.style.height = total === 0 ? '10px' : `${Math.round((progressCount / maxCount) * 180) + 20}px`;
      progressBar.querySelector('.chart-bar-val').textContent = progressCount;
    }
    if (reviewBar) {
      reviewBar.style.height = total === 0 ? '10px' : `${Math.round((reviewCount / maxCount) * 180) + 20}px`;
      reviewBar.querySelector('.chart-bar-val').textContent = reviewCount;
    }
    if (resolvedBar) {
      resolvedBar.style.height = total === 0 ? '10px' : `${Math.round((resolvedCount / maxCount) * 180) + 20}px`;
      resolvedBar.querySelector('.chart-bar-val').textContent = resolvedCount;
    }

    const breached = state.tickets.filter(t => t.slaStatus === 'breached').length;
    const complianceRate = total > 0 ? Math.round(((total - breached) / total) * 100) : 100;
    const complianceText = document.getElementById('dash-compliance-rate');
    const complianceBar = document.getElementById('dash-compliance-bar');
    if (complianceText) complianceText.textContent = `${complianceRate}%`;
    if (complianceBar) complianceBar.style.width = `${complianceRate}%`;

    const uniqueById = new Map();
    [...state.tickets, ...state.permanentHistory].forEach(t => uniqueById.set(t.id, t));
    const ratedTickets = Array.from(uniqueById.values()).filter(t => t.csat && t.csat.score);
    const csatEl = document.getElementById('dash-csat-score');
    if (csatEl) {
      if (ratedTickets.length > 0) {
        const avg = ratedTickets.reduce((sum, t) => sum + t.csat.score, 0) / ratedTickets.length;
        csatEl.textContent = `${avg.toFixed(1)} / 5.0 ★`;
      } else {
        csatEl.textContent = `5.0 / 5.0 ★`;
      }
    }
  }

  function renderEmployees() {
    const tbody = document.getElementById('employees-table-body');
    const badge = document.getElementById('sidebar-employees-count');
    if (badge) badge.textContent = state.employees.length;
    if (!tbody) return;

    tbody.innerHTML = state.employees.map(emp => {
      const roleBadgeClass = emp.role === 'ADMIN' ? 'badge-priority-critical' : emp.role === 'SERVICE_PROVIDER' ? 'badge-status-progress' : 'badge-status-open';
      const pwdStatus = emp.passwordChanged ? '<span style="color:#10B981; font-weight:600;">Custom Password</span>' : '<span style="color:var(--text-tertiary); font-style:italic;">Default (first 5 letters)</span>';

      return `
        <tr>
          <td>
            <div class="assignee-cell">
              <div class="small-avatar">${emp.avatar}</div>
              <span style="font-weight: 600; color: var(--text-primary);">${escapeHtml(emp.name)}</span>
            </div>
          </td>
          <td style="font-family: var(--font-mono); font-size: 12.5px;">${escapeHtml(emp.email)}</td>
          <td><span class="tag-badge">${escapeHtml(emp.dept)}</span></td>
          <td><span class="badge ${roleBadgeClass}">${emp.role}</span></td>
          <td><span style="font-size: 11.5px;">${pwdStatus}</span></td>
          <td style="text-align: right;">
            <button class="btn-icon" style="color: #EF4444;" title="Delete" onclick="window.TicketingApp.deleteEmployee('${escapeHtml(emp.email)}')">
              <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="3 6 5 6 21 6"></polyline><path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6m3 0V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"></path></svg>
            </button>
          </td>
        </tr>
      `;
    }).join('');
  }

  function renderAssigneeDropdown() {
    const select = document.getElementById('drawer-assignee-select');
    if (!select) return;

    const staffList = state.employees.filter(e => e.role === 'SERVICE_PROVIDER' || e.role === 'ADMIN');
    select.innerHTML = `
      <option value="">Unassigned</option>
      ${staffList.map(s => `<option value="${escapeHtml(s.name)}">${escapeHtml(s.name)} (${s.role})</option>`).join('')}
    `;
  }

  async function changeAssignee(assigneeName) {
    if (!state.selectedTicketId) return;
    try {
      await apiFetch(`/api/tickets/${encodeURIComponent(state.selectedTicketId)}/assignee`, {
        method: 'PATCH',
        body: JSON.stringify({ assigneeName })
      });
      await loadWorkspaceData();
      render();
      showToast(`Assigned to ${assigneeName || 'Unassigned'}`);
    } catch (err) {
      alert(err.message);
    }
  }

  async function openTicketDrawer(ticketId) {
    let ticket = state.tickets.find(t => t.id === ticketId) || state.permanentHistory.find(t => t.id === ticketId);
    try {
      ticket = await apiFetch(`/api/tickets/${encodeURIComponent(ticketId)}`);
    } catch (err) {
      if (!ticket) {
        alert(err.message);
        return;
      }
    }

    state.selectedTicketId = ticketId;
    state.replyMode = 'customer';

    document.getElementById('drawer-ticket-id').textContent = ticket.id;
    document.getElementById('drawer-ticket-title').textContent = ticket.title;
    document.getElementById('drawer-ticket-desc').textContent = ticket.description;

    const statusSelect = document.getElementById('drawer-status-select');
    if (statusSelect) statusSelect.value = ticket.status;

    const prioritySelect = document.getElementById('drawer-priority-select');
    if (prioritySelect) prioritySelect.value = ticket.priority;

    const assigneeSelect = document.getElementById('drawer-assignee-select');
    if (assigneeSelect) assigneeSelect.value = ticket.assignee ? ticket.assignee.name : '';

    document.getElementById('drawer-requester').textContent = `${ticket.requester.name} (${ticket.requester.email})`;
    document.getElementById('drawer-category').textContent = ticket.category || 'General';
    document.getElementById('drawer-sla').textContent = getLiveSLAInfo(ticket).text;

    const tabInternal = document.getElementById('tab-reply-internal');
    if (state.auth.role === 'EMPLOYEE') {
      if (statusSelect) statusSelect.disabled = true;
      if (prioritySelect) prioritySelect.disabled = true;
      if (assigneeSelect) assigneeSelect.disabled = true;
      if (tabInternal) tabInternal.style.display = 'none';
    } else {
      if (statusSelect) statusSelect.disabled = false;
      if (prioritySelect) prioritySelect.disabled = false;
      if (assigneeSelect) assigneeSelect.disabled = false;
      if (tabInternal) tabInternal.style.display = 'block';
    }

    const blastBox = document.getElementById('drawer-blast-radius-box');
    const blastCountEl = document.getElementById('drawer-blast-radius-count');
    const autoEscTag = document.getElementById('drawer-auto-escalated-tag');
    const subList = document.getElementById('drawer-subscribers-list');

    if (blastBox && ticket.affectedUsers && ticket.affectedUsers.length > 0) {
      const count = ticket.blastRadius || ticket.affectedUsers.length;
      if (blastCountEl) blastCountEl.textContent = `👥 ${count} Impacted Colleagues`;
      if (autoEscTag) autoEscTag.style.display = (ticket.blastRadius >= 5) ? 'inline-block' : 'none';
      if (subList) {
        subList.innerHTML = ticket.affectedUsers.map(email => `
          <span class="affected-subscriber-chip">
            <svg width="11" height="11" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2"></path><circle cx="12" cy="7" r="4"></circle></svg>
            ${escapeHtml(email)}
          </span>
        `).join('');
      }
      blastBox.style.display = 'block';
    } else if (blastBox) {
      blastBox.style.display = 'none';
    }

    renderDrawerAttachments(ticket);
    renderDrawerCSAT(ticket);
    renderDrawerTimeline(ticket);

    const drawerBackdrop = document.getElementById('ticket-detail-drawer');
    if (drawerBackdrop) drawerBackdrop.classList.add('open');
  }

  function renderDrawerAttachments(ticket) {
    const box = document.getElementById('drawer-attachments-box');
    const list = document.getElementById('drawer-attachments-list');
    if (!box || !list) return;

    if (ticket.attachments && ticket.attachments.length > 0) {
      list.innerHTML = ticket.attachments.map((att, idx) => `
        <div class="drawer-attachment-item" onclick="window.TicketingApp.previewAttachment('${ticket.id}', ${idx})" title="Click to view file">
          ${att.isImage
            ? `<img src="${att.url}" style="width:22px; height:22px; object-fit:cover; border-radius:3px;" alt="preview">`
            : `<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" style="color:var(--primary);"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path><polyline points="14 2 14 8 20 8"></polyline></svg>`}
          <span style="font-weight:600;">${escapeHtml(att.name)}</span>
          <span style="font-size:11px; color:var(--text-tertiary);">(${escapeHtml(att.size)})</span>
          <span style="font-size:11px; color:var(--primary); margin-left:4px;">↗</span>
        </div>
      `).join('');
      box.style.display = 'block';
    } else {
      box.style.display = 'none';
      list.innerHTML = '';
    }
  }

  function renderDrawerCSAT(ticket) {
    const csatBox = document.getElementById('drawer-csat-box');
    if (!csatBox) return;

    if (ticket.status !== 'resolved') {
      csatBox.style.display = 'none';
      return;
    }

    csatBox.style.display = 'block';
    const badge = document.getElementById('drawer-csat-status-badge');
    const starBtns = document.querySelectorAll('#drawer-star-rating-container .star-btn');
    const inputGroup = document.getElementById('drawer-csat-input-group');
    const feedbackInput = document.getElementById('drawer-csat-feedback-input');
    const resultBox = document.getElementById('drawer-csat-result');
    const subtitle = document.getElementById('drawer-csat-subtitle');

    if (ticket.csat && ticket.csat.score) {
      if (badge) {
        badge.textContent = `★ ${ticket.csat.score}.0 / 5.0 Rated`;
        badge.className = 'csat-score-badge';
      }
      if (subtitle) subtitle.textContent = `Feedback provided by ${escapeHtml(ticket.csat.ratedBy || 'Requester')}:`;
      starBtns.forEach(btn => {
        const starVal = parseInt(btn.getAttribute('data-star'), 10);
        btn.classList.toggle('active', starVal <= ticket.csat.score);
        btn.disabled = true;
        btn.style.cursor = 'default';
      });
      if (inputGroup) inputGroup.style.display = 'none';
      if (resultBox) {
        resultBox.innerHTML = `
          <div style="background:var(--bg-card-alt); border-radius:var(--radius-sm); padding:8px 10px; border:1px solid var(--border-subtle); margin-top:4px;">
            <strong>Feedback:</strong> <span style="font-style:italic; color:var(--text-primary);">"${escapeHtml(ticket.csat.feedback || 'Satisfactory resolution.')}"</span>
            <div style="font-size:10.5px; color:var(--text-tertiary); margin-top:3px;">Logged ${escapeHtml(ticket.csat.ratedAt || 'recently')}</div>
          </div>
        `;
        resultBox.style.display = 'block';
      }
    } else {
      state.activeCSATRating = 0;
      if (badge) {
        badge.textContent = 'Pending Feedback';
        badge.className = 'csat-score-badge';
      }
      if (subtitle) subtitle.textContent = 'How satisfied are you with the resolution provided by IT Support?';
      starBtns.forEach(btn => {
        btn.classList.remove('active');
        btn.disabled = false;
        btn.style.cursor = 'pointer';
      });
      if (inputGroup) inputGroup.style.display = 'none';
      if (feedbackInput) feedbackInput.value = '';
      if (resultBox) {
        resultBox.style.display = 'none';
        resultBox.innerHTML = '';
      }
    }
  }

  function setCSATRating(score) {
    let ticket = state.tickets.find(t => t.id === state.selectedTicketId) || state.permanentHistory.find(t => t.id === state.selectedTicketId);
    if (!ticket || ticket.status !== 'resolved' || (ticket.csat && ticket.csat.score)) return;

    state.activeCSATRating = score;
    const starBtns = document.querySelectorAll('#drawer-star-rating-container .star-btn');
    starBtns.forEach(btn => {
      const val = parseInt(btn.getAttribute('data-star'), 10);
      btn.classList.toggle('active', val <= score);
    });

    const inputGroup = document.getElementById('drawer-csat-input-group');
    if (inputGroup) inputGroup.style.display = 'block';
    const feedbackInput = document.getElementById('drawer-csat-feedback-input');
    if (feedbackInput) feedbackInput.focus();
  }

  async function submitCSATRating() {
    if (!state.selectedTicketId || state.activeCSATRating < 1) {
      alert('Please select a star rating first.');
      return;
    }

    const feedbackInput = document.getElementById('drawer-csat-feedback-input');
    const feedback = feedbackInput ? feedbackInput.value.trim() : '';

    try {
      const updated = await apiFetch(`/api/tickets/${encodeURIComponent(state.selectedTicketId)}/csat`, {
        method: 'POST',
        body: JSON.stringify({
          score: state.activeCSATRating,
          feedback
        })
      });
      await loadWorkspaceData();
      renderDrawerCSAT(updated);
      renderDrawerTimeline(updated);
      render();
      showToast(`Thank you! ${state.activeCSATRating}-Star CSAT rating recorded.`);
    } catch (err) {
      alert(err.message);
    }
  }

  // ==========================================================================
  // SCREENSHOT & DIAGNOSTIC FILE ATTACHMENTS (MULTIPART TO MYSQL)
  // ==========================================================================
  function formatFileSize(bytes) {
    if (bytes < 1024) return bytes + ' B';
    if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB';
    return (bytes / (1024 * 1024)).toFixed(1) + ' MB';
  }

  function handleFileInputChange(files) {
    if (!files || files.length === 0) return;
    const validFiles = Array.from(files);

    validFiles.forEach(file => {
      if (file.size > 5 * 1024 * 1024) {
        alert(`File "${file.name}" exceeds the 5MB corporate attachment limit.`);
        return;
      }
      const isImage = file.type.startsWith('image/');
      if (isImage) {
        const reader = new FileReader();
        reader.onload = (e) => {
          state.pendingAttachments.push({
            rawFile: file,
            name: file.name,
            size: formatFileSize(file.size),
            type: file.type,
            isImage: true,
            dataUrl: e.target.result
          });
          renderAttachmentPreviews();
        };
        reader.readAsDataURL(file);
      } else {
        state.pendingAttachments.push({
          rawFile: file,
          name: file.name,
          size: formatFileSize(file.size),
          type: file.type,
          isImage: false,
          dataUrl: null
        });
        renderAttachmentPreviews();
      }
    });
  }

  function renderAttachmentPreviews() {
    const container = document.getElementById('new-ticket-attachment-previews');
    if (!container) return;
    if (!state.pendingAttachments || state.pendingAttachments.length === 0) {
      container.innerHTML = '';
      return;
    }
    container.innerHTML = state.pendingAttachments.map((att, index) => `
      <div class="attachment-thumb-card">
        ${att.isImage
          ? `<img src="${att.dataUrl}" class="attachment-thumb-img" alt="${escapeHtml(att.name)}">`
          : `<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" style="color:var(--primary);"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path><polyline points="14 2 14 8 20 8"></polyline></svg>`}
        <div style="overflow:hidden; text-overflow:ellipsis; white-space:nowrap; flex:1;">
          <div style="font-weight:600; overflow:hidden; text-overflow:ellipsis;" title="${escapeHtml(att.name)}">${escapeHtml(att.name)}</div>
          <span style="font-size:10px; color:var(--text-tertiary);">${att.size}</span>
        </div>
        <button type="button" class="attachment-remove-btn" onclick="window.TicketingApp.removePendingAttachment(${index})" title="Remove attachment">✕</button>
      </div>
    `).join('');
  }

  function removePendingAttachment(index) {
    state.pendingAttachments.splice(index, 1);
    renderAttachmentPreviews();
  }

  function previewAttachment(ticketId, index) {
    const ticket = state.tickets.find(t => t.id === ticketId) || state.permanentHistory.find(t => t.id === ticketId);
    if (!ticket || !ticket.attachments || !ticket.attachments[index]) return;
    const att = ticket.attachments[index];
    window.open(att.url, '_blank');
  }

  function renderDrawerTimeline(ticket) {
    const timelineContainer = document.getElementById('drawer-timeline-feed');
    if (!timelineContainer) return;

    if (!ticket.timeline || ticket.timeline.length === 0) {
      timelineContainer.innerHTML = `<div style="color:var(--text-tertiary); font-size:12.5px;">No activity logged yet.</div>`;
      return;
    }

    timelineContainer.innerHTML = ticket.timeline.map(item => {
      if (state.auth.role === 'EMPLOYEE' && item.type === 'internal') return '';
      const isInternal = item.type === 'internal';
      return `
        <div class="timeline-item ${isInternal ? 'internal-note' : ''}">
          <div class="timeline-item-header">
            <span class="timeline-author">
              ${escapeHtml(item.author)}
              ${isInternal ? '<span style="font-size:10px; text-transform:uppercase; margin-left:6px; background:var(--border-strong); color:var(--text-primary); padding:1px 5px; border-radius:4px;">Internal Note</span>' : ''}
            </span>
            <span class="timeline-timestamp">${escapeHtml(item.timestamp)}</span>
          </div>
          <div class="timeline-content">${escapeHtml(item.content)}</div>
        </div>
      `;
    }).join('');
  }

  function closeTicketDrawer() {
    const drawerBackdrop = document.getElementById('ticket-detail-drawer');
    if (drawerBackdrop) drawerBackdrop.classList.remove('open');
    state.selectedTicketId = null;
  }

  async function submitReply() {
    const textarea = document.getElementById('drawer-reply-input');
    const content = textarea ? textarea.value.trim() : '';
    if (!content || !state.selectedTicketId) return;

    try {
      const updated = await apiFetch(`/api/tickets/${encodeURIComponent(state.selectedTicketId)}/replies`, {
        method: 'POST',
        body: JSON.stringify({
          type: state.replyMode,
          content
        })
      });
      await loadWorkspaceData();
      renderDrawerTimeline(updated);
      render();
      textarea.value = '';
      showToast(state.replyMode === 'internal' ? 'Internal note added' : 'Response posted');
    } catch (err) {
      alert(err.message);
    }
  }

  // ==========================================================================
  // OUTAGE STORM SHIELD: SERVER-SIDE + INSTANT INCIDENT CLUSTERING
  // ==========================================================================
  function onTicketTitleInput(value) {
    const shield = document.getElementById('outage-storm-shield');
    if (!shield || state.stormShieldDismissed) return;

    if (!value || value.trim().length < 3) {
      shield.style.display = 'none';
      shield.innerHTML = '';
      return;
    }

    clearTimeout(outageMatchDebounceTimer);
    outageMatchDebounceTimer = setTimeout(async () => {
      try {
        const res = await apiFetch(`/api/tickets/match?q=${encodeURIComponent(value.trim())}`);
        if (!res || !res.matched || !res.ticket) {
          shield.style.display = 'none';
          shield.innerHTML = '';
          return;
        }
        renderStormShieldMatch(shield, res.ticket);
      } catch (_) {}
    }, 180);
  }

  function renderStormShieldMatch(shield, match) {
    const blastCount = match.blastRadius || (match.affectedUsers ? match.affectedUsers.length : 1);
    const statusMeta = STATUS_CONFIG[match.status] || STATUS_CONFIG.progress;
    const userEmail = (state.auth.user && state.auth.user.email) ? state.auth.user.email.toLowerCase() : '';
    const alreadySubscribed = match.affectedUsers && match.affectedUsers.map(e => e.toLowerCase()).includes(userEmail);

    if (alreadySubscribed) {
      shield.innerHTML = `
        <div class="storm-shield-header">
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2"></polygon></svg>
          <span>Active Incident Match: ${escapeHtml(match.id)} — ${escapeHtml(match.title)}</span>
        </div>
        <div class="storm-shield-body">
          You are already subscribed to this ongoing incident! Our support tier is working on it, and you will receive an automatic broadcast notification when it's resolved.
        </div>
        <div class="storm-shield-actions">
          <button type="button" class="btn btn-secondary" onclick="window.TicketingApp.closeModals(); window.TicketingApp.openTicketDrawer('${match.id}');" style="padding:6px 12px; font-size:12px;">
            View Incident Status & Blast Radius →
          </button>
        </div>
      `;
      shield.style.display = 'block';
      return;
    }

    shield.innerHTML = `
      <div class="storm-shield-header">
        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2"></polygon></svg>
        <span>⚡ Ongoing Incident Detected: ${escapeHtml(match.id)} — ${escapeHtml(match.title)}</span>
      </div>
      <div class="storm-shield-body">
        Our IT Support Tier is already actively investigating this exact issue. Instead of creating a duplicate ticket, join this incident below to track the fix and receive immediate resolution alerts.
      </div>
      <div class="storm-shield-meta">
        <div><strong>Status:</strong> <span class="badge ${statusMeta.class}" style="font-size:10.5px; padding:2px 7px;">${statusMeta.label}</span></div>
        <div><strong>Assigned To:</strong> ${match.assignee ? escapeHtml(match.assignee.name) : 'IT Support Tier'}</div>
        <div><strong>Blast Radius:</strong> <span class="blast-radius-counter-pill">👥 ${blastCount} Impacted</span></div>
        <div><strong>SLA:</strong> ${escapeHtml(getLiveSLAInfo(match).text)}</div>
      </div>
      <div class="storm-shield-actions">
        <button type="button" class="btn-me-too" onclick="window.TicketingApp.subscribeToOutage('${match.id}')">
          <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><path d="M16 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"></path><circle cx="8.5" cy="7.5" r="4"></circle><line x1="20" y1="8" x2="20" y2="14"></line><line x1="23" y1="11" x2="17" y2="11"></line></svg>
          <span>I'm Also Affected (+1)</span>
        </button>
        <button type="button" class="btn-dismiss-shield" onclick="window.TicketingApp.dismissStormShield()">
          Submit Separate Ticket Anyway
        </button>
      </div>
    `;
    shield.style.display = 'block';
  }

  function dismissStormShield() {
    state.stormShieldDismissed = true;
    const shield = document.getElementById('outage-storm-shield');
    if (shield) shield.style.display = 'none';
  }

  async function subscribeToOutage(ticketId) {
    try {
      const updated = await apiFetch(`/api/tickets/${encodeURIComponent(ticketId)}/subscribe`, {
        method: 'POST'
      });
      await loadWorkspaceData();
      closeCreateModal();
      render();
      showToast(`✓ Subscribed to ${updated.id}! You and ${updated.blastRadius - 1} colleagues will receive resolution alerts.`);
    } catch (err) {
      alert(err.message);
    }
  }

  function openCreateModal() {
    const modal = document.getElementById('create-ticket-modal');
    if (modal) modal.classList.add('open');

    state.stormShieldDismissed = false;
    const shield = document.getElementById('outage-storm-shield');
    if (shield) {
      shield.style.display = 'none';
      shield.innerHTML = '';
    }

    const nameInput = document.getElementById('new-ticket-requester-name');
    const emailInput = document.getElementById('new-ticket-requester-email');
    if (nameInput) nameInput.value = state.auth.user.name;
    if (emailInput) emailInput.value = state.auth.user.email;

    const titleInput = document.getElementById('new-ticket-title');
    if (titleInput) {
      titleInput.value = '';
      titleInput.focus();
    }
  }

  function closeCreateModal() {
    const modal = document.getElementById('create-ticket-modal');
    if (modal) modal.classList.remove('open');
    state.stormShieldDismissed = false;
    const shield = document.getElementById('outage-storm-shield');
    if (shield) {
      shield.style.display = 'none';
      shield.innerHTML = '';
    }
    state.pendingAttachments = [];
    renderAttachmentPreviews();
    const form = document.getElementById('create-ticket-form');
    if (form) form.reset();
  }

  async function handleCreateTicket(e) {
    e.preventDefault();
    const title = document.getElementById('new-ticket-title').value.trim();
    const description = document.getElementById('new-ticket-desc').value.trim();
    const requesterName = document.getElementById('new-ticket-requester-name').value.trim() || state.auth.user.name;
    const requesterEmail = document.getElementById('new-ticket-requester-email').value.trim() || state.auth.user.email;
    const priority = document.getElementById('new-ticket-priority').value;
    const category = document.getElementById('new-ticket-category').value;

    if (!title) return;

    if (!isCorporateEmail(requesterEmail)) {
      alert(`Requester email must belong to the corporate domain @${ALLOWED_CORPORATE_DOMAIN}.`);
      return;
    }

    const formData = new FormData();
    formData.append('title', title);
    formData.append('description', description);
    formData.append('requesterName', requesterName);
    formData.append('requesterEmail', requesterEmail);
    formData.append('priority', priority);
    formData.append('category', category);
    state.pendingAttachments.forEach(att => {
      if (att.rawFile) {
        formData.append('files', att.rawFile);
      }
    });

    try {
      const created = await apiFetch('/api/tickets', {
        method: 'POST',
        body: formData
      });
      state.pendingAttachments = [];
      renderAttachmentPreviews();
      await loadWorkspaceData();
      closeCreateModal();
      render();
      showToast(`Corporate ticket ${created.id} saved to MySQL & Audit Vault`);
    } catch (err) {
      alert(err.message);
    }
  }

  async function clearAllTickets() {
    if (!confirm('Clear the active triage queue? Note: All ticket records will remain permanently preserved in the MySQL History Vault.')) {
      return;
    }
    try {
      await apiFetch('/api/tickets/active-queue', { method: 'DELETE' });
      await loadWorkspaceData();
      render();
      showToast('Active queue cleared. Permanent Vault records remain safe.');
    } catch (err) {
      alert(err.message);
    }
  }

  function exportHistoryLog() {
    window.location.href = '/api/vault/export';
    showToast('Exporting permanent MySQL audit history...');
  }

  function showToast(message) {
    const container = document.getElementById('toast-container');
    if (!container) return;

    const toast = document.createElement('div');
    toast.className = 'toast';
    toast.innerHTML = `
      <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="var(--primary)" stroke-width="2"><path d="M22 11.08V12a10 10 0 1 1-5.93-9.14"></path><polyline points="22 4 12 14.01 9 11.01"></polyline></svg>
      <span>${escapeHtml(message)}</span>
    `;
    container.appendChild(toast);

    setTimeout(() => {
      toast.style.opacity = '0';
      toast.style.transform = 'translateY(10px)';
      toast.style.transition = 'all 0.3s ease';
      setTimeout(() => toast.remove(), 300);
    }, 3000);
  }

  function escapeHtml(str) {
    if (!str) return '';
    return String(str).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
  }

  function setupEventListeners() {
    ['theme-btn-light', 'auth-theme-btn-light'].forEach(id => {
      const btn = document.getElementById(id);
      if (btn) btn.addEventListener('click', () => applyTheme('light'));
    });

    ['theme-btn-dark', 'auth-theme-btn-dark'].forEach(id => {
      const btn = document.getElementById(id);
      if (btn) btn.addEventListener('click', () => applyTheme('dark'));
    });

    const vendorLink = document.getElementById('btn-open-vendor-login');
    if (vendorLink) vendorLink.addEventListener('click', openVendorLogin);

    const logoutBtn = document.getElementById('btn-logout');
    if (logoutBtn) logoutBtn.addEventListener('click', logout);

    const searchInput = document.getElementById('global-search-input');
    if (searchInput) {
      searchInput.addEventListener('input', (e) => {
        state.searchQuery = e.target.value;
        render();
      });
    }

    document.querySelectorAll('[data-view-target]').forEach(btn => {
      btn.addEventListener('click', () => {
        const view = btn.getAttribute('data-view-target');
        state.activeView = view;

        document.querySelectorAll('[data-view-target]').forEach(b => b.classList.remove('active'));
        btn.classList.add('active');

        document.querySelectorAll('.nav-item').forEach(nav => {
          nav.classList.toggle('active', nav.getAttribute('data-view') === view);
        });

        render();
      });
    });

    document.querySelectorAll('.nav-item[data-view]').forEach(item => {
      item.addEventListener('click', () => {
        const view = item.getAttribute('data-view');
        state.activeView = view;

        document.querySelectorAll('.nav-item').forEach(n => n.classList.remove('active'));
        item.classList.add('active');

        document.querySelectorAll('[data-view-target]').forEach(b => {
          b.classList.toggle('active', b.getAttribute('data-view-target') === view);
        });

        render();
      });
    });

    const statusSelect = document.getElementById('filter-status-select');
    if (statusSelect) {
      statusSelect.addEventListener('change', (e) => {
        state.statusFilter = e.target.value;
        render();
      });
    }

    const prioritySelect = document.getElementById('filter-priority-select');
    if (prioritySelect) {
      prioritySelect.addEventListener('change', (e) => {
        state.priorityFilter = e.target.value;
        render();
      });
    }

    const categorySelect = document.getElementById('filter-category-select');
    if (categorySelect) {
      categorySelect.addEventListener('change', (e) => {
        state.categoryFilter = e.target.value;
        render();
      });
    }

    document.querySelectorAll('[data-quick-filter]').forEach(btn => {
      btn.addEventListener('click', () => {
        const filter = btn.getAttribute('data-quick-filter');
        state.activeQuickFilter = filter;
        document.querySelectorAll('[data-quick-filter]').forEach(b => b.classList.remove('active'));
        btn.classList.add('active');
        render();
      });
    });

    const resetBtn = document.getElementById('filter-reset-btn');
    if (resetBtn) {
      resetBtn.addEventListener('click', () => {
        state.searchQuery = '';
        state.statusFilter = 'all';
        state.priorityFilter = 'all';
        state.categoryFilter = 'all';
        state.activeQuickFilter = 'all';

        if (searchInput) searchInput.value = '';
        if (statusSelect) statusSelect.value = 'all';
        if (prioritySelect) prioritySelect.value = 'all';
        if (categorySelect) categorySelect.value = 'all';

        document.querySelectorAll('[data-quick-filter]').forEach(b => {
          b.classList.toggle('active', b.getAttribute('data-quick-filter') === 'all');
        });

        render();
        showToast('Filters reset');
      });
    }

    const btnOpenCreate = document.getElementById('btn-open-create-modal');
    if (btnOpenCreate) btnOpenCreate.addEventListener('click', openCreateModal);

    const btnCloseModal = document.getElementById('modal-close-btn');
    if (btnCloseModal) btnCloseModal.addEventListener('click', closeCreateModal);

    const btnCancelModal = document.getElementById('modal-cancel-btn');
    if (btnCancelModal) btnCancelModal.addEventListener('click', closeCreateModal);

    const createForm = document.getElementById('create-ticket-form');
    if (createForm) createForm.addEventListener('submit', handleCreateTicket);

    const btnCloseDrawer = document.getElementById('drawer-close-btn');
    if (btnCloseDrawer) btnCloseDrawer.addEventListener('click', closeTicketDrawer);

    const drawerStatusSelect = document.getElementById('drawer-status-select');
    if (drawerStatusSelect) {
      drawerStatusSelect.addEventListener('change', async (e) => {
        if (!state.selectedTicketId) return;
        const newStatus = e.target.value;
        try {
          const updated = await apiFetch(`/api/tickets/${encodeURIComponent(state.selectedTicketId)}/status`, {
            method: 'PATCH',
            body: JSON.stringify({ status: newStatus })
          });
          await loadWorkspaceData();
          renderDrawerTimeline(updated);
          renderDrawerCSAT(updated);
          render();
          if (updated.status === 'resolved' && updated.blastRadius > 1) {
            showToast(`Broadcast resolution dispatched to all ${updated.blastRadius} impacted colleagues!`);
          } else {
            showToast(`Status updated to ${STATUS_CONFIG[updated.status].label}`);
          }
        } catch (err) {
          alert(err.message);
        }
      });
    }

    const drawerPrioritySelect = document.getElementById('drawer-priority-select');
    if (drawerPrioritySelect) {
      drawerPrioritySelect.addEventListener('change', async (e) => {
        if (!state.selectedTicketId) return;
        const newPriority = e.target.value;
        try {
          const updated = await apiFetch(`/api/tickets/${encodeURIComponent(state.selectedTicketId)}/priority`, {
            method: 'PATCH',
            body: JSON.stringify({ priority: newPriority })
          });
          await loadWorkspaceData();
          render();
          showToast(`Priority updated to ${PRIORITY_CONFIG[updated.priority].label}`);
        } catch (err) {
          alert(err.message);
        }
      });
    }

    const tabCustomer = document.getElementById('tab-reply-customer');
    const tabInternal = document.getElementById('tab-reply-internal');
    if (tabCustomer && tabInternal) {
      tabCustomer.addEventListener('click', () => {
        state.replyMode = 'customer';
        tabCustomer.classList.add('active');
        tabInternal.classList.remove('active');
        document.getElementById('drawer-reply-input').placeholder = 'Write a public response to customer...';
      });
      tabInternal.addEventListener('click', () => {
        state.replyMode = 'internal';
        tabInternal.classList.add('active');
        tabCustomer.classList.remove('active');
        document.getElementById('drawer-reply-input').placeholder = 'Add a private note visible only to support agents...';
      });
    }

    const dropzone = document.getElementById('ticket-attachment-dropzone');
    if (dropzone) {
      dropzone.addEventListener('dragover', (e) => {
        e.preventDefault();
        dropzone.classList.add('drag-active');
      });
      dropzone.addEventListener('dragleave', () => {
        dropzone.classList.remove('drag-active');
      });
      dropzone.addEventListener('drop', (e) => {
        e.preventDefault();
        dropzone.classList.remove('drag-active');
        if (e.dataTransfer && e.dataTransfer.files) {
          handleFileInputChange(e.dataTransfer.files);
        }
      });
    }

    window.addEventListener('keydown', (e) => {
      if (e.key === 'Escape') {
        closeCreateModal();
        closeTicketDrawer();
        closeModals();
      }
    });
  }

  window.TicketingApp = {
    openTicketDrawer,
    openCreateModal,
    openAddEmployeeModal,
    openProfileSecurityModal,
    handleAddEmployee,
    handleChangePassword,
    handleUpdateProfile,
    deleteEmployee,
    changeAssignee,
    clearAllTickets,
    exportHistoryLog,
    applyTheme,
    togglePasswordVisibility,
    prefillLogin,
    handleLogin,
    handleVendorLogin,
    updateGeneratedPasswordPreview,
    totpNext,
    submitReply,
    closeModals,
    logout,
    onTicketTitleInput,
    subscribeToOutage,
    dismissStormShield,
    handleKanbanDrop,
    handleFileInputChange,
    removePendingAttachment,
    previewAttachment,
    setCSATRating,
    submitCSATRating
  };

  document.addEventListener('DOMContentLoaded', init);
})();

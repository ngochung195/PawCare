(function () {
    'use strict';

    document.addEventListener('DOMContentLoaded', function () {
        const form = document.getElementById('careTaskForm');
        if (!form) return;

        const apiUrl = form.getAttribute('data-availability-url') || '/care/api/availability';
        const isEdit = form.getAttribute('data-is-edit') === 'true';
        const excludeTaskId = form.getAttribute('data-task-id') || '';

        const checkboxes = Array.from(document.querySelectorAll('.hh-catalog-cb'));
        const preservedChips = Array.from(document.querySelectorAll('.preserved-snapshot-chip'));
        const dateInput = document.getElementById('startDate');
        const timeInput = document.getElementById('scheduledTime');
        const assigneeSelect = document.getElementById('assignedToUserId');

        const summaryCount = document.getElementById('summaryCount');
        const summaryDuration = document.getElementById('summaryDuration');
        const summaryNames = document.getElementById('summaryNames');
        const summaryWindowWrap = document.getElementById('summaryWindowWrap');
        const summaryWindow = document.getElementById('summaryWindow');
        const checklistClientError = document.getElementById('checklistClientError');
        const formValidationError = document.getElementById('smartFormValidationError');

        const modeTabA = document.getElementById('modeTabAssigneeFirst');
        const modeTabB = document.getElementById('modeTabTimeFirst');
        const assigneeGroup = document.getElementById('assigneePickerGroup');
        const timeInputGroup = document.getElementById('timeInputPickerGroup');

        const stateBox = document.getElementById('availabilityStateBox');
        const invalidatedBanner = document.getElementById('availabilityInvalidatedBanner');
        const busySummaryWrap = document.getElementById('availabilityBusySummary');
        const busySummaryList = document.getElementById('availabilityBusySummaryList');
        const slotSection = document.getElementById('availabilitySlotSection');
        const slotGrid = document.getElementById('availabilitySlotGrid');
        const memberSection = document.getElementById('availabilityMemberSection');
        const memberList = document.getElementById('availabilityMemberList');

        let currentMode = 'ASSIGNEE_FIRST';
        let debounceTimer = null;
        let activeController = null;
        let lastResponse = null;
        let isLoading = false;
        let hasApiError = false;
        let availabilityVerified = false;
        let serverDurationMinutes = 0;

        function getSelectedCatalogIds() {
            return checkboxes.filter(cb => cb.checked).map(cb => cb.value);
        }

        function hasAnyTaskSelected() {
            return getSelectedCatalogIds().length > 0 || preservedChips.length > 0;
        }

        function getEstimatedMinutes() {
            let total = 0;
            const checked = checkboxes.filter(cb => cb.checked);
            if (checked.length > 0) {
                checked.forEach(cb => {
                    total += parseInt(cb.getAttribute('data-minutes') || '0', 10);
                });
            } else if (preservedChips.length > 0) {
                preservedChips.forEach(chip => {
                    total += parseInt(chip.getAttribute('data-minutes') || '0', 10);
                });
            }
            return total;
        }

        function parseMinutesOfDay(hhmm) {
            if (!hhmm || !hhmm.includes(':')) return null;
            const parts = hhmm.split(':');
            const h = parseInt(parts[0], 10);
            const m = parseInt(parts[1], 10);
            if (isNaN(h) || isNaN(m)) return null;
            return h * 60 + m;
        }

        function formatEndTime(startStr, addMins) {
            const startTotal = parseMinutesOfDay(startStr);
            if (startTotal === null || addMins <= 0) return '';
            const endTotal = startTotal + addMins;
            const nextDay = endTotal >= 1440;
            const mod = endTotal % 1440;
            const hh = String(Math.floor(mod / 60)).padStart(2, '0');
            const mm = String(mod % 60).padStart(2, '0');
            return startStr + ' → ' + hh + ':' + mm + (nextDay ? ' (+1 ngày)' : '');
        }

        function formatIsoTime(isoDateTime) {
            if (!isoDateTime || typeof isoDateTime !== 'string') return '';
            const idx = isoDateTime.indexOf('T');
            if (idx === -1) return isoDateTime;
            return isoDateTime.substring(idx + 1, idx + 6);
        }

        function showInvalidated(message) {
            if (!invalidatedBanner) return;
            if (!message) {
                invalidatedBanner.classList.add('d-none');
                invalidatedBanner.textContent = '';
            } else {
                invalidatedBanner.textContent = message;
                invalidatedBanner.classList.remove('d-none');
            }
        }

        function showFormError(message) {
            if (!formValidationError) return;
            if (!message) {
                formValidationError.classList.add('d-none');
                formValidationError.textContent = '';
            } else {
                formValidationError.textContent = message;
                formValidationError.classList.remove('d-none');
            }
        }

        function refreshSummary() {
            let count = 0;
            let totalMinutes = 0;
            const names = [];

            checkboxes.forEach(cb => {
                const card = cb.closest('.paw-checklist-card');
                if (cb.checked) {
                    if (card) card.classList.add('is-selected');
                    count += 1;
                    totalMinutes += parseInt(cb.getAttribute('data-minutes') || '0', 10);
                    names.push(cb.getAttribute('data-name') || '');
                } else {
                    if (card) card.classList.remove('is-selected');
                }
            });

            if (count === 0 && preservedChips.length > 0) {
                preservedChips.forEach(chip => {
                    count += 1;
                    totalMinutes += parseInt(chip.getAttribute('data-minutes') || '0', 10);
                    names.push(chip.getAttribute('data-name') || '');
                });
            }

            if (summaryCount) summaryCount.textContent = count + ' công việc';
            if (summaryDuration) summaryDuration.textContent = totalMinutes + ' phút';
            if (summaryNames) summaryNames.textContent = names.length > 0 ? names.join(', ') : 'Chưa chọn công việc nào.';

            const winText = formatEndTime(timeInput ? timeInput.value : '', totalMinutes);
            if (summaryWindow && summaryWindowWrap) {
                if (winText) {
                    summaryWindow.textContent = winText;
                    summaryWindowWrap.classList.remove('d-none');
                } else {
                    summaryWindowWrap.classList.add('d-none');
                }
            }

            if (count > 0 && checklistClientError) {
                checklistClientError.classList.add('d-none');
            }
        }

        function clearPanels() {
            if (busySummaryWrap) busySummaryWrap.classList.add('d-none');
            if (busySummaryList) busySummaryList.innerHTML = '';
            if (slotSection) slotSection.classList.add('d-none');
            if (slotGrid) slotGrid.innerHTML = '';
            if (memberSection) memberSection.classList.add('d-none');
            if (memberList) memberList.innerHTML = '';
        }

        function renderStateMessage(kind, text, showRetry) {
            if (!stateBox) return;
            stateBox.innerHTML = '';
            if (!text) {
                stateBox.classList.add('d-none');
                return;
            }
            stateBox.className = 'p-3 rounded-3 small mb-2';
            if (kind === 'loading') {
                stateBox.style.backgroundColor = '#FFFBF4';
                stateBox.style.border = '1px solid #FFD6B0';
                stateBox.style.color = '#9A3412';
            } else if (kind === 'error') {
                stateBox.style.backgroundColor = '#FEF2F2';
                stateBox.style.border = '1px solid #FECACA';
                stateBox.style.color = '#991B1B';
            } else {
                stateBox.style.backgroundColor = 'var(--color-surface-subtle)';
                stateBox.style.border = '1px solid var(--color-border)';
                stateBox.style.color = 'var(--color-text-secondary)';
            }

            const msgEl = document.createElement('div');
            msgEl.textContent = text;
            stateBox.appendChild(msgEl);

            if (showRetry) {
                const retryBtn = document.createElement('button');
                retryBtn.type = 'button';
                retryBtn.id = 'retryAvailabilityBtn';
                retryBtn.className = 'paw-btn paw-btn-secondary paw-btn-sm mt-2';
                retryBtn.textContent = 'Thử lại kiểm tra lịch trống';
                retryBtn.addEventListener('click', function () {
                    triggerFetch(true);
                });
                stateBox.appendChild(retryBtn);
            }
            stateBox.classList.remove('d-none');
        }

        function setMode(mode) {
            currentMode = mode;
            if (modeTabA && modeTabB) {
                const isA = mode === 'ASSIGNEE_FIRST';
                modeTabA.classList.toggle('is-active', isA);
                modeTabA.setAttribute('aria-selected', String(isA));
                modeTabB.classList.toggle('is-active', !isA);
                modeTabB.setAttribute('aria-selected', String(!isA));
            }
            if (assigneeGroup) {
                assigneeGroup.classList.toggle('d-none', mode !== 'ASSIGNEE_FIRST');
            }
            if (timeInputGroup) {
                timeInputGroup.classList.toggle('d-none', mode !== 'TIME_FIRST');
            }
            showFormError('');
            triggerFetch(true);
        }

        function updateSlotHighlights() {
            if (!slotGrid || !lastResponse || lastResponse.mode !== 'ASSIGNEE_FIRST') return;
            const selectedStart = timeInput ? timeInput.value : '';
            const startMins = parseMinutesOfDay(selectedStart);
            const dur = serverDurationMinutes || getEstimatedMinutes();
            const endMins = startMins !== null && dur > 0 ? startMins + dur : null;

            const buttons = Array.from(slotGrid.querySelectorAll('.paw-slot-btn'));
            buttons.forEach(btn => {
                btn.classList.remove('is-selected-start', 'is-in-selected-range');
                btn.setAttribute('aria-pressed', 'false');
                const slotStartStr = btn.getAttribute('data-start');
                const slotMins = parseMinutesOfDay(slotStartStr);
                if (startMins !== null && slotMins !== null) {
                    if (slotStartStr === selectedStart) {
                        btn.classList.add('is-selected-start');
                        btn.setAttribute('aria-pressed', 'true');
                    } else if (endMins !== null && slotMins > startMins && slotMins < endMins) {
                        btn.classList.add('is-in-selected-range');
                    }
                }
            });
        }

        function renderAssigneeFirst(data) {
            clearPanels();
            serverDurationMinutes = data.durationMinutes || getEstimatedMinutes();

            if (Array.isArray(data.busyIntervals) && data.busyIntervals.length > 0 && busySummaryWrap && busySummaryList) {
                data.busyIntervals.forEach(b => {
                    const chip = document.createElement('span');
                    chip.className = 'paw-badge paw-badge-muted tabular-nums';
                    chip.textContent = b.startTimeLabel + '–' + b.endTimeLabel + ' · ' + b.petName;
                    busySummaryList.appendChild(chip);
                });
                busySummaryWrap.classList.remove('d-none');
            }

            const slots = Array.isArray(data.slots) ? data.slots : [];
            const availableSlots = slots.filter(s => s.available);

            // Validate previously selected time against new slots
            const currentVal = timeInput ? timeInput.value : '';
            if (currentVal) {
                const match = slots.find(s => s.startTime === currentVal);
                if (!match || !match.available) {
                    timeInput.value = '';
                    refreshSummary();
                    availabilityVerified = false;
                    showInvalidated(
                        'Khung giờ ' + currentVal + ' không còn khả dụng với tổng thời lượng '
                        + serverDurationMinutes + ' phút. Vui lòng chọn lại giờ trống bên dưới.'
                    );
                } else {
                    availabilityVerified = true;
                    showInvalidated('');
                }
            } else {
                availabilityVerified = false;
            }

            if (availableSlots.length === 0) {
                renderStateMessage(
                    'empty',
                    'Không còn khung giờ trống phù hợp cho ' + (data.assignedToName || 'thành viên này')
                    + ' trong ngày đã chọn (tổng thời lượng ' + serverDurationMinutes + ' phút).',
                    false
                );
            } else {
                renderStateMessage('', '', false);
            }

            if (slotGrid && slotSection) {
                slots.forEach(slot => {
                    const btn = document.createElement('button');
                    btn.type = 'button';
                    btn.className = 'paw-slot-btn' + (slot.available ? '' : ' is-busy');
                    btn.setAttribute('data-start', slot.startTime);
                    btn.disabled = !slot.available;
                    btn.title = slot.available
                        ? ('Khả dụng: ' + slot.startTime + ' → ' + slot.endTime)
                        : (slot.unavailableReason || 'Khung giờ đang bận');
                    btn.setAttribute('aria-label', btn.title);

                    const startSpan = document.createElement('span');
                    startSpan.className = 'paw-slot-start';
                    startSpan.textContent = slot.startTime;

                    const endSpan = document.createElement('span');
                    endSpan.className = 'paw-slot-end';
                    endSpan.textContent = '→ ' + slot.endTime;

                    const statusSpan = document.createElement('span');
                    statusSpan.className = 'paw-slot-status ' + (slot.available ? 'paw-slot-status-free' : 'paw-slot-status-busy');
                    if (slot.available) {
                        statusSpan.textContent = 'Khả dụng';
                    } else if (slot.conflictingPetName) {
                        statusSpan.textContent = 'Bận · ' + slot.conflictingPetName;
                    } else {
                        statusSpan.textContent = 'Ngoài giờ';
                    }

                    btn.appendChild(startSpan);
                    btn.appendChild(endSpan);
                    btn.appendChild(statusSpan);

                    if (slot.available) {
                        btn.addEventListener('click', function () {
                            if (timeInput) timeInput.value = slot.startTime;
                            availabilityVerified = true;
                            showInvalidated('');
                            showFormError('');
                            refreshSummary();
                            updateSlotHighlights();
                        });
                    }
                    slotGrid.appendChild(btn);
                });
                slotSection.classList.remove('d-none');
                updateSlotHighlights();
            }
        }

        function renderTimeFirst(data) {
            clearPanels();
            serverDurationMinutes = data.durationMinutes || getEstimatedMinutes();
            const members = Array.isArray(data.members) ? data.members : [];
            const selectableMembers = members.filter(m => m.available && m.assignable);

            // Validate previously selected assignee against new time window
            const currentAssignee = assigneeSelect ? assigneeSelect.value : '';
            if (currentAssignee) {
                const match = members.find(m => String(m.userId) === String(currentAssignee));
                if (!match || !match.available || !match.assignable) {
                    assigneeSelect.value = '';
                    availabilityVerified = false;
                    showInvalidated(
                        'Người phụ trách đã chọn trước đó hiện không khả dụng trong khung giờ '
                        + data.startTime + '–' + data.endTime + '. Vui lòng chọn thành viên khả dụng bên dưới.'
                    );
                } else {
                    availabilityVerified = true;
                    showInvalidated('');
                }
            } else {
                availabilityVerified = false;
            }

            if (selectableMembers.length === 0) {
                renderStateMessage(
                    'empty',
                    'Không có thành viên khả dụng trong khung giờ ' + data.startTime + '–' + data.endTime
                    + '. Hãy thử chọn giờ bắt đầu hoặc ngày khác.',
                    false
                );
            } else {
                renderStateMessage('', '', false);
            }

            if (memberList && memberSection) {
                members.forEach(m => {
                    const canPick = m.available && m.assignable;
                    const isSelected = assigneeSelect && String(assigneeSelect.value) === String(m.userId) && canPick;

                    const card = document.createElement('button');
                    card.type = 'button';
                    card.className = 'paw-member-card'
                        + (canPick ? '' : ' is-unavailable')
                        + (isSelected ? ' is-selected' : '');
                    card.disabled = !canPick;
                    card.setAttribute('data-user-id', String(m.userId));
                    card.setAttribute('aria-pressed', String(isSelected));

                    const avatar = document.createElement('span');
                    avatar.className = 'paw-member-avatar';
                    if (m.avatarUrl) {
                        const img = document.createElement('img');
                        img.src = m.avatarUrl;
                        img.alt = m.fullName || 'Thành viên';
                        avatar.appendChild(img);
                    } else {
                        avatar.textContent = (m.fullName || 'U').trim().charAt(0).toUpperCase();
                    }

                    const body = document.createElement('span');
                    body.className = 'flex-grow-1';
                    body.style.minWidth = '0';

                    const topRow = document.createElement('span');
                    topRow.className = 'd-flex flex-wrap align-items-center justify-content-between gap-2';

                    const nameEl = document.createElement('strong');
                    nameEl.style.fontSize = 'var(--text-sm)';
                    nameEl.textContent = m.fullName || 'Thành viên';

                    const badge = document.createElement('span');
                    if (canPick) {
                        badge.className = 'paw-badge paw-badge-success';
                        badge.textContent = 'Khả dụng';
                    } else if (!m.available) {
                        badge.className = 'paw-badge paw-badge-muted';
                        badge.textContent = 'Đang bận';
                    } else {
                        badge.className = 'paw-badge paw-badge-muted';
                        badge.textContent = 'Chỉ Chủ hộ được phân công';
                    }

                    topRow.appendChild(nameEl);
                    topRow.appendChild(badge);
                    body.appendChild(topRow);

                    if (!m.available && m.unavailableReason) {
                        const reasonEl = document.createElement('span');
                        reasonEl.className = 'd-block small mt-1';
                        reasonEl.style.color = '#6B7280';
                        const conflictRange = (m.busyStart && m.busyEnd)
                            ? ('[' + formatIsoTime(m.busyStart) + '–' + formatIsoTime(m.busyEnd) + '] ')
                            : '';
                        reasonEl.textContent = conflictRange + m.unavailableReason;
                        body.appendChild(reasonEl);
                    } else if (canPick) {
                        const okEl = document.createElement('span');
                        okEl.className = 'd-block small mt-1';
                        okEl.style.color = 'var(--color-text-secondary)';
                        okEl.textContent = 'Trống toàn bộ khung giờ ' + data.startTime + ' → ' + data.endTime;
                        body.appendChild(okEl);
                    }

                    card.appendChild(avatar);
                    card.appendChild(body);

                    if (canPick) {
                        card.addEventListener('click', function () {
                            if (assigneeSelect) assigneeSelect.value = String(m.userId);
                            availabilityVerified = true;
                            showInvalidated('');
                            showFormError('');
                            Array.from(memberList.querySelectorAll('.paw-member-card')).forEach(el => {
                                const active = el === card;
                                el.classList.toggle('is-selected', active);
                                el.setAttribute('aria-pressed', String(active));
                            });
                        });
                    }
                    memberList.appendChild(card);
                });
                memberSection.classList.remove('d-none');
            }
        }

        function runAvailabilityFetch() {
            if (activeController) {
                activeController.abort();
            }
            hasApiError = false;
            availabilityVerified = false;
            lastResponse = null;

            if (!hasAnyTaskSelected()) {
                clearPanels();
                renderStateMessage('info', 'Hãy chọn ít nhất một công việc ở danh sách để kiểm tra khung giờ trống.', false);
                return;
            }
            const dateVal = dateInput ? dateInput.value : '';
            if (!dateVal) {
                clearPanels();
                renderStateMessage('info', 'Vui lòng chọn ngày chăm sóc để kiểm tra khả dụng.', false);
                return;
            }

            const params = new URLSearchParams();
            params.set('mode', currentMode);
            params.set('date', dateVal);
            getSelectedCatalogIds().forEach(id => params.append('catalogIds', id));
            if (isEdit && excludeTaskId) {
                params.set('excludeTaskId', excludeTaskId);
            }

            if (currentMode === 'ASSIGNEE_FIRST') {
                const assigneeVal = assigneeSelect ? assigneeSelect.value : '';
                if (!assigneeVal) {
                    clearPanels();
                    renderStateMessage('info', 'Hãy chọn người phụ trách để xem bảng khung giờ trống trong ngày.', false);
                    return;
                }
                params.set('assignedTo', assigneeVal);
            } else {
                const timeVal = timeInput ? timeInput.value : '';
                if (!timeVal) {
                    clearPanels();
                    renderStateMessage('info', 'Hãy chọn giờ bắt đầu để kiểm tra thành viên đang rảnh.', false);
                    return;
                }
                params.set('startTime', timeVal.substring(0, 5));
            }

            isLoading = true;
            renderStateMessage('loading', 'Đang kiểm tra lịch trống từ hệ thống...', false);
            activeController = new AbortController();

            fetch(apiUrl + '?' + params.toString(), {
                method: 'GET',
                headers: { 'Accept': 'application/json' },
                credentials: 'same-origin',
                signal: activeController.signal
            })
                .then(async res => {
                    const contentType = res.headers.get('content-type') || '';
                    if (!contentType.includes('application/json')) {
                        throw new Error('Phiên đăng nhập đã hết hạn hoặc máy chủ trả về phản hồi không hợp lệ.');
                    }
                    const payload = await res.json();
                    if (!res.ok) {
                        throw new Error(payload.message || 'Không thể kiểm tra lịch trống lúc này.');
                    }
                    return payload;
                })
                .then(data => {
                    isLoading = false;
                    hasApiError = false;
                    lastResponse = data;
                    if (data.mode === 'ASSIGNEE_FIRST') {
                        renderAssigneeFirst(data);
                    } else {
                        renderTimeFirst(data);
                    }
                })
                .catch(err => {
                    if (err && err.name === 'AbortError') return;
                    isLoading = false;
                    hasApiError = true;
                    availabilityVerified = false;
                    clearPanels();
                    renderStateMessage(
                        'error',
                        (err && err.message) ? err.message : 'Lỗi kết nối khi kiểm tra lịch trống. Không thể xác nhận dữ liệu cũ.',
                        true
                    );
                });
        }

        function triggerFetch(immediate) {
            if (debounceTimer) clearTimeout(debounceTimer);
            if (immediate) {
                runAvailabilityFetch();
            } else {
                debounceTimer = setTimeout(runAvailabilityFetch, 250);
            }
        }

        if (modeTabA) {
            modeTabA.addEventListener('click', function () {
                setMode('ASSIGNEE_FIRST');
            });
        }
        if (modeTabB) {
            modeTabB.addEventListener('click', function () {
                setMode('TIME_FIRST');
            });
        }

        checkboxes.forEach(cb => cb.addEventListener('change', function () {
            refreshSummary();
            showFormError('');
            triggerFetch(false);
        }));

        if (dateInput) {
            dateInput.addEventListener('change', function () {
                showFormError('');
                triggerFetch(false);
            });
        }

        if (assigneeSelect) {
            assigneeSelect.addEventListener('change', function () {
                showFormError('');
                if (currentMode === 'ASSIGNEE_FIRST') {
                    triggerFetch(true);
                }
            });
        }

        if (timeInput) {
            timeInput.addEventListener('change', function () {
                refreshSummary();
                showFormError('');
                if (currentMode === 'TIME_FIRST') {
                    triggerFetch(false);
                }
            });
        }

        form.addEventListener('submit', function (e) {
            const errors = [];
            if (!hasAnyTaskSelected()) {
                if (checklistClientError) checklistClientError.classList.remove('d-none');
                errors.push('Vui lòng chọn ít nhất một công việc chăm sóc.');
            }
            if (!dateInput || !dateInput.value) {
                errors.push('Vui lòng chọn ngày bắt đầu.');
            }
            if (!timeInput || !timeInput.value) {
                errors.push('Vui lòng chọn giờ bắt đầu khả dụng.');
            }
            if (!assigneeSelect || !assigneeSelect.value) {
                errors.push('Vui lòng chọn người phụ trách khả dụng.');
            }
            if (isLoading) {
                errors.push('Hệ thống đang kiểm tra lịch trống, vui lòng chờ giây lát.');
            } else if (hasApiError) {
                errors.push('Không thể xác minh lịch trống do lỗi kết nối. Vui lòng bấm "Thử lại kiểm tra lịch trống".');
            } else if (!availabilityVerified) {
                errors.push('Lựa chọn thời gian hoặc người phụ trách chưa được xác minh khả dụng. Vui lòng chọn một khung giờ / thành viên khả dụng.');
            }

            if (errors.length > 0) {
                e.preventDefault();
                e.stopPropagation();
                showFormError(errors[0]);
                if (formValidationError) {
                    formValidationError.scrollIntoView({ behavior: 'smooth', block: 'center' });
                }
            }
        });

        // Initial setup: if assignee is not yet chosen and there is a default member (e.g. non-owner or first active member), keep user choice or wait cleanly
        refreshSummary();
        if (assigneeSelect && assigneeSelect.value) {
            setMode('ASSIGNEE_FIRST');
        } else if (timeInput && timeInput.value) {
            setMode('TIME_FIRST');
        } else {
            setMode('ASSIGNEE_FIRST');
        }
    });
})();

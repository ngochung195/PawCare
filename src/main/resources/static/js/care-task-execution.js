(function () {
    'use strict';

    document.addEventListener('DOMContentLoaded', function () {
        const root = document.getElementById('careTaskExecutionRoot');
        if (!root) return;

        const taskId = root.getAttribute('data-task-id');
        const isEditable = root.getAttribute('data-editable') === 'true';
        const csrfToken = root.getAttribute('data-csrf-token') || '';
        const csrfHeader = root.getAttribute('data-csrf-header') || 'X-CSRF-TOKEN';

        const stepsApiBase = '/care/api/tasks/' + taskId + '/steps';
        const photosApiBase = '/care/api/tasks/' + taskId + '/photos';

        // Checklist elements
        const checklistFeedback = document.getElementById('checklistFeedback');
        const checklistProgressText = document.getElementById('checklistProgressText');
        const checklistProgressBar = document.getElementById('checklistProgressBar');
        const checklistContainer = document.getElementById('checklistStepsContainer');
        const addStepForm = document.getElementById('addAdHocStepForm');
        const addStepTitle = document.getElementById('adHocStepTitle');
        const addStepInstructions = document.getElementById('adHocStepInstructions');
        const addStepBtn = document.getElementById('addAdHocStepBtn');

        // Photo elements
        const photoFeedback = document.getElementById('photoUploadFeedback');
        const photoUploadForm = document.getElementById('careTaskPhotoUploadForm');
        const photoTypeSelect = document.getElementById('photoImageType');
        const photoFileInput = document.getElementById('photoFileInput');
        const photoCaptionInput = document.getElementById('photoCaptionInput');
        const photoPreviewWrap = document.getElementById('photoPreviewWrap');
        const photoPreviewImg = document.getElementById('photoPreviewImg');
        const photoPreviewName = document.getElementById('photoPreviewName');
        const photoUploadProgressWrap = document.getElementById('photoUploadProgressWrap');
        const photoUploadProgressBar = document.getElementById('photoUploadProgressBar');
        const photoUploadBtn = document.getElementById('uploadPhotoBtn');

        const gridBefore = document.getElementById('photoGridBefore');
        const gridAfter = document.getElementById('photoGridAfter');
        const gridOther = document.getElementById('photoGridOther');

        // Complete task guard
        const completeForm = document.getElementById('completeCareTaskForm');
        const completeBtn = document.getElementById('completeCareTaskBtn');

        // Lightbox modal
        const lightboxModalEl = document.getElementById('pawPhotoLightboxModal');
        const lightboxImg = document.getElementById('pawPhotoLightboxImg');
        const lightboxCaption = document.getElementById('pawPhotoLightboxCaption');

        let currentChecklist = null;
        let previewObjectUrl = null;
        let isCompleting = false;

        function apiHeaders(isJson) {
            const headers = { 'Accept': 'application/json' };
            if (isJson) headers['Content-Type'] = 'application/json';
            if (csrfToken && csrfHeader) headers[csrfHeader] = csrfToken;
            return headers;
        }

        function showFeedback(el, kind, message) {
            if (!el) return;
            if (!message) {
                el.classList.add('d-none');
                el.textContent = '';
                return;
            }
            el.className = 'p-2 px-3 rounded-3 small mb-3';
            if (kind === 'error') {
                el.style.backgroundColor = '#FEF2F2';
                el.style.border = '1px solid #FECACA';
                el.style.color = '#991B1B';
            } else if (kind === 'success') {
                el.style.backgroundColor = '#F0FDF4';
                el.style.border = '1px solid #BBF7D0';
                el.style.color = '#166534';
            } else {
                el.style.backgroundColor = '#FFFBF4';
                el.style.border = '1px solid #FFD6B0';
                el.style.color = '#9A3412';
            }
            el.textContent = message;
            el.classList.remove('d-none');
        }

        function openLightbox(url, caption) {
            if (!lightboxModalEl || !lightboxImg) {
                window.open(url, '_blank', 'noopener');
                return;
            }
            lightboxImg.src = url;
            lightboxImg.alt = caption || 'Ảnh minh chứng chăm sóc';
            if (lightboxCaption) lightboxCaption.textContent = caption || '';
            if (window.bootstrap && window.bootstrap.Modal) {
                window.bootstrap.Modal.getOrCreateInstance(lightboxModalEl).show();
            }
        }

        // Bind lightbox for server-rendered CareLog thumbnails too
        document.addEventListener('click', function (e) {
            const trigger = e.target.closest('[data-lightbox-url]');
            if (trigger) {
                e.preventDefault();
                openLightbox(trigger.getAttribute('data-lightbox-url'), trigger.getAttribute('data-lightbox-caption'));
            }
        });

        async function apiJson(url, options) {
            const res = await fetch(url, Object.assign({ credentials: 'same-origin' }, options));
            if (res.status === 204) return null;
            const ct = res.headers.get('content-type') || '';
            const payload = ct.includes('application/json') ? await res.json() : null;
            if (!res.ok) {
                throw new Error((payload && payload.message) ? payload.message : 'Thao tác thất bại, vui lòng thử lại.');
            }
            return payload;
        }

        function renderChecklist(data) {
            currentChecklist = data;
            if (!checklistContainer) return;

            const total = data.totalSteps || 0;
            const doneCount = (data.completedSteps || 0) + (data.skippedSteps || 0);
            const pct = total > 0 ? Math.round((doneCount * 100) / total) : 0;

            if (checklistProgressText) {
                checklistProgressText.textContent = 'Hoàn thành ' + (data.completedSteps || 0) + '/' + total + ' bước'
                    + ((data.skippedSteps || 0) > 0 ? (' · Bỏ qua ' + data.skippedSteps) : '');
            }
            if (checklistProgressBar) {
                checklistProgressBar.style.width = pct + '%';
            }

            checklistContainer.innerHTML = '';
            const steps = Array.isArray(data.steps) ? data.steps : [];
            if (steps.length === 0) {
                const empty = document.createElement('div');
                empty.className = 'p-3 rounded-3 text-center small';
                empty.style.backgroundColor = 'var(--color-surface-subtle)';
                empty.style.border = '1px solid var(--color-border)';
                empty.style.color = 'var(--color-text-secondary)';
                empty.textContent = 'Chưa có bước checklist nào cho lượt này. Bạn có thể thêm bước phát sinh bên dưới.';
                checklistContainer.appendChild(empty);
                return;
            }

            steps.forEach((step, idx) => {
                const row = document.createElement('div');
                row.className = 'paw-exec-step-row'
                    + (step.status === 'COMPLETED' ? ' is-completed' : '')
                    + (step.status === 'SKIPPED' ? ' is-skipped' : '');

                const header = document.createElement('div');
                header.className = 'd-flex flex-wrap align-items-start justify-content-between gap-2';

                const left = document.createElement('div');
                left.className = 'flex-grow-1';
                left.style.minWidth = '0';

                const badgeRow = document.createElement('div');
                badgeRow.className = 'd-flex flex-wrap align-items-center gap-1 mb-1';

                const numBadge = document.createElement('span');
                numBadge.className = 'paw-badge paw-badge-muted tabular-nums';
                numBadge.textContent = 'Bước ' + step.stepOrder;
                badgeRow.appendChild(numBadge);

                const statusBadge = document.createElement('span');
                statusBadge.className = 'paw-badge ' + (
                    step.status === 'COMPLETED' ? 'paw-badge-success'
                        : (step.status === 'SKIPPED' ? 'paw-badge-muted' : 'paw-badge-warning')
                );
                statusBadge.textContent = step.statusDisplayName || step.status;
                badgeRow.appendChild(statusBadge);

                if (step.adHoc) {
                    const adHocBadge = document.createElement('span');
                    adHocBadge.className = 'paw-badge paw-badge-muted';
                    adHocBadge.textContent = 'Phát sinh';
                    badgeRow.appendChild(adHocBadge);
                } else if (step.itemNameSnapshot) {
                    const itemBadge = document.createElement('span');
                    itemBadge.className = 'paw-badge paw-badge-muted';
                    itemBadge.textContent = step.itemNameSnapshot;
                    badgeRow.appendChild(itemBadge);
                }

                const titleEl = document.createElement('div');
                titleEl.className = 'fw-semibold';
                titleEl.style.fontSize = 'var(--text-sm)';
                titleEl.textContent = step.titleSnapshot;

                left.appendChild(badgeRow);
                left.appendChild(titleEl);

                if (step.instructionsSnapshot) {
                    const instrEl = document.createElement('div');
                    instrEl.className = 'small mt-1';
                    instrEl.style.color = 'var(--color-text-secondary)';
                    instrEl.textContent = step.instructionsSnapshot;
                    left.appendChild(instrEl);
                }
                if (step.notes) {
                    const noteEl = document.createElement('div');
                    noteEl.className = 'small mt-1 fst-italic';
                    noteEl.style.color = '#92400E';
                    noteEl.textContent = 'Ghi chú: ' + step.notes;
                    left.appendChild(noteEl);
                }
                if (step.performedByName) {
                    const perfEl = document.createElement('div');
                    perfEl.className = 'small mt-1';
                    perfEl.style.color = 'var(--color-text-secondary)';
                    perfEl.textContent = 'Thực hiện: ' + step.performedByName
                        + (step.performedAtFormatted ? (' · ' + step.performedAtFormatted) : '');
                    left.appendChild(perfEl);
                }

                header.appendChild(left);
                row.appendChild(header);

                if (isEditable && !step.locked) {
                    const actions = document.createElement('div');
                    actions.className = 'paw-exec-step-actions';

                    if (step.status === 'PENDING') {
                        const btnDone = document.createElement('button');
                        btnDone.type = 'button';
                        btnDone.className = 'paw-btn paw-btn-primary paw-btn-sm';
                        btnDone.textContent = 'Hoàn thành';
                        btnDone.addEventListener('click', () => handleStepAction(step.id, 'complete', btnDone));
                        actions.appendChild(btnDone);

                        const btnSkip = document.createElement('button');
                        btnSkip.type = 'button';
                        btnSkip.className = 'paw-btn paw-btn-secondary paw-btn-sm';
                        btnSkip.textContent = 'Bỏ qua';
                        btnSkip.addEventListener('click', () => handleStepAction(step.id, 'skip', btnSkip));
                        actions.appendChild(btnSkip);

                        const btnEdit = document.createElement('button');
                        btnEdit.type = 'button';
                        btnEdit.className = 'paw-btn paw-btn-secondary paw-btn-sm';
                        btnEdit.textContent = 'Sửa';
                        btnEdit.addEventListener('click', () => handleEditStep(step));
                        actions.appendChild(btnEdit);
                    } else {
                        const btnReopen = document.createElement('button');
                        btnReopen.type = 'button';
                        btnReopen.className = 'paw-btn paw-btn-secondary paw-btn-sm';
                        btnReopen.textContent = 'Mở lại';
                        btnReopen.addEventListener('click', () => handleStepAction(step.id, 'reopen', btnReopen));
                        actions.appendChild(btnReopen);
                    }

                    if (idx > 0) {
                        const btnUp = document.createElement('button');
                        btnUp.type = 'button';
                        btnUp.className = 'paw-btn paw-btn-secondary paw-btn-sm';
                        btnUp.setAttribute('aria-label', 'Di chuyển bước lên trên');
                        btnUp.textContent = '↑';
                        btnUp.addEventListener('click', () => handleReorder(idx, idx - 1));
                        actions.appendChild(btnUp);
                    }
                    if (idx < steps.length - 1) {
                        const btnDown = document.createElement('button');
                        btnDown.type = 'button';
                        btnDown.className = 'paw-btn paw-btn-secondary paw-btn-sm';
                        btnDown.setAttribute('aria-label', 'Di chuyển bước xuống dưới');
                        btnDown.textContent = '↓';
                        btnDown.addEventListener('click', () => handleReorder(idx, idx + 1));
                        actions.appendChild(btnDown);
                    }

                    row.appendChild(actions);
                }

                checklistContainer.appendChild(row);
            });
        }

        async function refreshChecklist() {
            try {
                const data = await apiJson(stepsApiBase, { method: 'GET', headers: apiHeaders(false) });
                renderChecklist(data);
            } catch (err) {
                showFeedback(checklistFeedback, 'error', err.message);
            }
        }

        async function handleStepAction(stepId, action, triggerBtn) {
            let notes = null;
            if (action === 'skip') {
                const entered = window.prompt('Lý do bỏ qua bước (có thể để trống):', '');
                if (entered === null) return;
                notes = entered;
            }
            if (triggerBtn) triggerBtn.disabled = true;
            showFeedback(checklistFeedback, 'info', 'Đang cập nhật bước...');
            try {
                await apiJson(stepsApiBase + '/' + stepId + '/' + action, {
                    method: 'POST',
                    headers: apiHeaders(true),
                    body: action === 'reopen' ? undefined : JSON.stringify({ notes: notes })
                });
                showFeedback(checklistFeedback, 'success', 'Đã cập nhật trạng thái bước thành công.');
                await refreshChecklist();
            } catch (err) {
                showFeedback(checklistFeedback, 'error', err.message);
            } finally {
                if (triggerBtn) triggerBtn.disabled = false;
            }
        }

        async function handleEditStep(step) {
            const newTitle = window.prompt('Tiêu đề bước:', step.titleSnapshot || '');
            if (newTitle === null) return;
            const newNotes = window.prompt('Ghi chú cho bước (tùy chọn):', step.notes || '');
            if (newNotes === null) return;
            showFeedback(checklistFeedback, 'info', 'Đang lưu thay đổi bước...');
            try {
                await apiJson(stepsApiBase + '/' + step.id, {
                    method: 'PUT',
                    headers: apiHeaders(true),
                    body: JSON.stringify({ title: newTitle, notes: newNotes })
                });
                showFeedback(checklistFeedback, 'success', 'Đã cập nhật nội dung bước.');
                await refreshChecklist();
            } catch (err) {
                showFeedback(checklistFeedback, 'error', err.message);
            }
        }

        async function handleReorder(fromIdx, toIdx) {
            if (!currentChecklist || !Array.isArray(currentChecklist.steps)) return;
            const ids = currentChecklist.steps.map(s => s.id);
            const moved = ids.splice(fromIdx, 1)[0];
            ids.splice(toIdx, 0, moved);
            showFeedback(checklistFeedback, 'info', 'Đang sắp xếp lại thứ tự...');
            try {
                const updated = await apiJson(stepsApiBase + '/reorder', {
                    method: 'PUT',
                    headers: apiHeaders(true),
                    body: JSON.stringify({ orderedStepIds: ids })
                });
                renderChecklist(updated);
                showFeedback(checklistFeedback, 'success', 'Đã cập nhật thứ tự các bước.');
            } catch (err) {
                showFeedback(checklistFeedback, 'error', err.message);
            }
        }

        if (addStepForm) {
            addStepForm.addEventListener('submit', async function (e) {
                e.preventDefault();
                e.stopPropagation();
                const title = addStepTitle ? addStepTitle.value.trim() : '';
                if (!title) {
                    showFeedback(checklistFeedback, 'error', 'Vui lòng nhập tiêu đề bước phát sinh.');
                    return;
                }
                if (addStepBtn) addStepBtn.disabled = true;
                showFeedback(checklistFeedback, 'info', 'Đang thêm bước phát sinh...');
                try {
                    await apiJson(stepsApiBase, {
                        method: 'POST',
                        headers: apiHeaders(true),
                        body: JSON.stringify({
                            title: title,
                            instructions: addStepInstructions ? addStepInstructions.value.trim() : null
                        })
                    });
                    if (addStepTitle) addStepTitle.value = '';
                    if (addStepInstructions) addStepInstructions.value = '';
                    showFeedback(checklistFeedback, 'success', 'Đã thêm bước phát sinh vào checklist.');
                    await refreshChecklist();
                } catch (err) {
                    showFeedback(checklistFeedback, 'error', err.message);
                } finally {
                    if (addStepBtn) addStepBtn.disabled = false;
                }
            });
        }

        // Photo rendering & upload
        function renderPhotoGrid(container, list, emptyText) {
            if (!container) return;
            container.innerHTML = '';
            if (!list || list.length === 0) {
                const empty = document.createElement('div');
                empty.className = 'small text-muted';
                empty.textContent = emptyText;
                container.appendChild(empty);
                return;
            }
            const grid = document.createElement('div');
            grid.className = 'paw-photo-grid';

            list.forEach(p => {
                const card = document.createElement('div');
                card.className = 'paw-photo-card';

                const thumbBtn = document.createElement('button');
                thumbBtn.type = 'button';
                thumbBtn.className = 'paw-photo-thumb-btn';
                thumbBtn.setAttribute('aria-label', 'Xem ảnh ' + (p.caption || p.imageTypeDisplayName));
                thumbBtn.addEventListener('click', () => openLightbox(
                    p.contentUrl,
                    p.imageTypeDisplayName + (p.caption ? (' — ' + p.caption) : '')
                ));

                const img = document.createElement('img');
                img.src = p.contentUrl;
                img.alt = p.caption || p.imageTypeDisplayName;
                img.loading = 'lazy';
                thumbBtn.appendChild(img);
                card.appendChild(thumbBtn);

                const meta = document.createElement('div');
                meta.className = 'paw-photo-meta';
                const cap = document.createElement('div');
                cap.className = 'fw-semibold text-truncate';
                cap.style.color = 'var(--color-text-primary)';
                cap.textContent = p.caption || p.originalFilename;
                meta.appendChild(cap);

                const sub = document.createElement('div');
                sub.textContent = p.uploadedByName + (p.uploadedAtFormatted ? (' · ' + p.uploadedAtFormatted) : '');
                meta.appendChild(sub);

                if (p.canDelete && isEditable) {
                    const delBtn = document.createElement('button');
                    delBtn.type = 'button';
                    delBtn.className = 'btn btn-link p-0 text-danger small mt-1';
                    delBtn.textContent = 'Xóa ảnh';
                    delBtn.addEventListener('click', () => handleDeletePhoto(p.id, delBtn));
                    meta.appendChild(delBtn);
                }

                card.appendChild(meta);
                grid.appendChild(card);
            });
            container.appendChild(grid);
        }

        async function refreshPhotos() {
            try {
                const list = await apiJson(photosApiBase, { method: 'GET', headers: apiHeaders(false) });
                const arr = Array.isArray(list) ? list : [];
                renderPhotoGrid(gridBefore, arr.filter(p => p.imageType === 'BEFORE'), 'Chưa có ảnh trước khi chăm sóc.');
                renderPhotoGrid(gridAfter, arr.filter(p => p.imageType === 'AFTER'), 'Chưa có ảnh sau khi chăm sóc.');
                renderPhotoGrid(gridOther, arr.filter(p => p.imageType === 'OTHER'), 'Chưa có ảnh bổ sung.');
            } catch (err) {
                showFeedback(photoFeedback, 'error', err.message);
            }
        }

        async function handleDeletePhoto(photoId, triggerBtn) {
            if (!window.confirm('Bạn có chắc chắn muốn xóa ảnh minh chứng này?')) return;
            if (triggerBtn) triggerBtn.disabled = true;
            try {
                await apiJson(photosApiBase + '/' + photoId, {
                    method: 'DELETE',
                    headers: apiHeaders(false)
                });
                showFeedback(photoFeedback, 'success', 'Đã xóa ảnh minh chứng.');
                await refreshPhotos();
            } catch (err) {
                showFeedback(photoFeedback, 'error', err.message);
                if (triggerBtn) triggerBtn.disabled = false;
            }
        }

        if (photoFileInput) {
            photoFileInput.addEventListener('change', function () {
                showFeedback(photoFeedback, '', '');
                if (previewObjectUrl) {
                    URL.revokeObjectURL(previewObjectUrl);
                    previewObjectUrl = null;
                }
                const file = photoFileInput.files && photoFileInput.files[0];
                if (!file) {
                    if (photoPreviewWrap) photoPreviewWrap.classList.add('d-none');
                    return;
                }
                const allowed = ['image/jpeg', 'image/png', 'image/webp'];
                if (!allowed.includes(file.type)) {
                    showFeedback(photoFeedback, 'error', 'Chỉ chấp nhận định dạng ảnh JPEG, PNG hoặc WebP.');
                    photoFileInput.value = '';
                    if (photoPreviewWrap) photoPreviewWrap.classList.add('d-none');
                    return;
                }
                previewObjectUrl = URL.createObjectURL(file);
                if (photoPreviewImg) photoPreviewImg.src = previewObjectUrl;
                if (photoPreviewName) {
                    photoPreviewName.textContent = file.name + ' (' + Math.max(1, Math.round(file.size / 1024)) + ' KB)';
                }
                if (photoPreviewWrap) photoPreviewWrap.classList.remove('d-none');
            });
        }

        if (photoUploadForm) {
            photoUploadForm.addEventListener('submit', function (e) {
                e.preventDefault();
                e.stopPropagation();
                const file = photoFileInput && photoFileInput.files && photoFileInput.files[0];
                if (!file) {
                    showFeedback(photoFeedback, 'error', 'Vui lòng chọn hoặc chụp một ảnh trước khi tải lên.');
                    return;
                }

                const formData = new FormData();
                formData.append('file', file);
                formData.append('imageType', photoTypeSelect ? photoTypeSelect.value : 'BEFORE');
                if (photoCaptionInput && photoCaptionInput.value.trim()) {
                    formData.append('caption', photoCaptionInput.value.trim());
                }

                if (photoUploadBtn) photoUploadBtn.disabled = true;
                if (photoUploadProgressWrap) photoUploadProgressWrap.classList.remove('d-none');
                if (photoUploadProgressBar) photoUploadProgressBar.style.width = '10%';
                showFeedback(photoFeedback, 'info', 'Đang tải ảnh lên hệ thống...');

                const xhr = new XMLHttpRequest();
                xhr.open('POST', photosApiBase, true);
                xhr.setRequestHeader('Accept', 'application/json');
                if (csrfToken && csrfHeader) xhr.setRequestHeader(csrfHeader, csrfToken);

                xhr.upload.onprogress = function (evt) {
                    if (evt.lengthComputable && photoUploadProgressBar) {
                        const pct = Math.min(95, Math.round((evt.loaded * 100) / evt.total));
                        photoUploadProgressBar.style.width = pct + '%';
                    }
                };

                xhr.onload = async function () {
                    if (photoUploadBtn) photoUploadBtn.disabled = false;
                    if (photoUploadProgressBar) photoUploadProgressBar.style.width = '100%';
                    setTimeout(() => {
                        if (photoUploadProgressWrap) photoUploadProgressWrap.classList.add('d-none');
                    }, 300);

                    if (xhr.status >= 200 && xhr.status < 300) {
                        if (photoFileInput) photoFileInput.value = '';
                        if (photoCaptionInput) photoCaptionInput.value = '';
                        if (photoPreviewWrap) photoPreviewWrap.classList.add('d-none');
                        showFeedback(photoFeedback, 'success', 'Đã tải ảnh minh chứng thành công.');
                        await refreshPhotos();
                    } else {
                        let msg = 'Không thể tải ảnh lên. Vui lòng kiểm tra định dạng và dung lượng.';
                        try {
                            const errJson = JSON.parse(xhr.responseText);
                            if (errJson && errJson.message) msg = errJson.message;
                        } catch (ignored) {
                        }
                        showFeedback(photoFeedback, 'error', msg);
                    }
                };

                xhr.onerror = function () {
                    if (photoUploadBtn) photoUploadBtn.disabled = false;
                    if (photoUploadProgressWrap) photoUploadProgressWrap.classList.add('d-none');
                    showFeedback(photoFeedback, 'error', 'Lỗi kết nối mạng khi tải ảnh lên.');
                };

                xhr.send(formData);
            });
        }

        // Complete task confirmation guard + double-submit protection
        if (completeForm) {
            completeForm.addEventListener('submit', function (e) {
                if (isCompleting) {
                    e.preventDefault();
                    e.stopPropagation();
                    return;
                }
                const pendingCount = currentChecklist ? (currentChecklist.pendingSteps || 0) : 0;
                const msg = pendingCount > 0
                    ? ('Hiện vẫn còn ' + pendingCount + ' bước chưa được đánh dấu (các bước này sẽ KHÔNG bị tự động đánh dấu hoàn thành). Bạn có chắc chắn muốn xác nhận hoàn thành lượt chăm sóc này?')
                    : 'Xác nhận hoàn thành lượt chăm sóc và lưu kết quả cùng ảnh minh chứng vào Nhật ký chăm sóc?';
                if (!window.confirm(msg)) {
                    e.preventDefault();
                    e.stopPropagation();
                    return;
                }
                isCompleting = true;
                if (completeBtn) completeBtn.disabled = true;
            });
        }

        // Initial load
        refreshChecklist();
        refreshPhotos();
    });
})();

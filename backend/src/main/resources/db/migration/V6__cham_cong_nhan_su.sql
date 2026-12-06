-- =============================================================================
-- BƯỚC 6 (V6): CHẤM CÔNG + NHÂN SỰ (lịch ca, đơn xin nghỉ / tạm ứng)                  [Khối 10 - TV4]
-- -----------------------------------------------------------------------------
-- Chấm công (attendance): mỗi người tối đa 1 dòng / ngày.
--   Vào ca   : ghi check_in; có lịch ca hôm đó mà vào trễ quá 5 phút -> late_minutes
--   Nghỉ giữa: bấm Nghỉ ghi break_start, bấm Làm tiếp cộng số phút vào break_minutes
--   Ra ca    : ghi check_out; worked_minutes = (ra - vào) - phút nghỉ; về sớm so với lịch -> early_minutes
--   Lương tháng = giờ làm x lương giờ theo vai trò (app_settings: HOURLY_RATE_<VAI_TRÒ>) - tạm ứng đã duyệt
--
-- Lịch ca (work_schedules): quản lý xếp ai làm ngày nào, từ mấy giờ tới mấy giờ (mỗi người 1 ca / ngày).
-- Đơn (staff_requests): nhân viên xin NGHỈ (từ ngày - tới ngày) hoặc TẠM ỨNG (số tiền); quản lý duyệt / từ chối.
--
--   users 1───n attendance      users 1───n work_schedules      users 1───n staff_requests (người gửi, người duyệt)
-- =============================================================================

CREATE TABLE IF NOT EXISTS attendance (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id        INTEGER NOT NULL REFERENCES users (id),
    work_date      TEXT    NOT NULL,                     -- 'YYYY-MM-DD'
    check_in       TEXT    NOT NULL,                     -- 'YYYY-MM-DD HH:MM:SS'
    check_out      TEXT,                                 -- NULL = đang trong ca
    break_start    TEXT,                                 -- đang nghỉ giữa ca từ lúc này (NULL = không nghỉ)
    break_minutes  INTEGER NOT NULL DEFAULT 0,           -- tổng phút nghỉ giữa ca (không tính lương)
    late_minutes   INTEGER NOT NULL DEFAULT 0,           -- số phút vào trễ so với lịch ca (0 = đúng giờ / không có lịch)
    early_minutes  INTEGER NOT NULL DEFAULT 0,           -- số phút về sớm so với lịch ca
    worked_minutes INTEGER,                              -- phút làm thực tế, tính khi ra ca
    created_at     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    UNIQUE (user_id, work_date)                          -- 1 người 1 lần chấm công / ngày
);
CREATE INDEX IF NOT EXISTS idx_attendance_date ON attendance (work_date);

CREATE TABLE IF NOT EXISTS work_schedules (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id     INTEGER NOT NULL REFERENCES users (id),
    work_date   TEXT    NOT NULL,                        -- 'YYYY-MM-DD'
    start_time  TEXT    NOT NULL,                        -- 'HH:MM'
    end_time    TEXT    NOT NULL,                        -- 'HH:MM'
    note        TEXT,                                    -- vd 'Ca sáng', 'Đứng quầy'
    created_at  TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at  TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    UNIQUE (user_id, work_date),
    CHECK (start_time < end_time)                        -- so theo chữ 'HH:MM' cũng đúng thứ tự giờ
);
CREATE INDEX IF NOT EXISTS idx_schedules_date ON work_schedules (work_date);

CREATE TABLE IF NOT EXISTS staff_requests (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id       INTEGER NOT NULL REFERENCES users (id),          -- người gửi đơn
    type          TEXT    NOT NULL CHECK (type IN ('LEAVE', 'ADVANCE')),  -- LEAVE: xin nghỉ; ADVANCE: tạm ứng lương
    from_date     TEXT,                                            -- xin nghỉ: từ ngày
    to_date       TEXT,                                            -- xin nghỉ: tới ngày
    amount        INTEGER CHECK (amount IS NULL OR amount > 0),    -- tạm ứng: số tiền (đồng)
    reason        TEXT    NOT NULL,
    status        TEXT    NOT NULL DEFAULT 'PENDING'
                  CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
    decided_by    INTEGER REFERENCES users (id),                   -- người duyệt / từ chối
    decided_at    TEXT,
    decision_note TEXT,                                            -- lời nhắn khi duyệt / từ chối
    created_at    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime'))
);
CREATE INDEX IF NOT EXISTS idx_requests_status ON staff_requests (status);

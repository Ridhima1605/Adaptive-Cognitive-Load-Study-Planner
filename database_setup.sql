CREATE DATABASE IF NOT EXISTS cognitive_load_planner;
USE cognitive_load_planner;

-- 1. Students Table (Stores profile, H_max, and Crossover Group A/B)
CREATE TABLE students (
    student_id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(100) UNIQUE NOT NULL,
    h_max DOUBLE NOT NULL DEFAULT 3.0,          -- Max available study hours per day
    usual_session_min DOUBLE DEFAULT 25.0,    -- Rolling median of previous sessions
    current_load DOUBLE DEFAULT 0.0,          -- Smoothed load score [0, 1]
    current_load_level VARCHAR(20) DEFAULT 'Moderate',
    prev_load_level VARCHAR(20) DEFAULT 'Moderate',
    plan_mode VARCHAR(20) DEFAULT 'ADAPTIVE', -- 'ADAPTIVE' or 'FIXED' (for crossover study)
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 2. Topics Table (Stores difficulty, mastery, exam date, and repeated errors)
CREATE TABLE topics (
    topic_id INT AUTO_INCREMENT PRIMARY KEY,
    student_id INT NOT NULL,
    subject VARCHAR(100) NOT NULL,
    topic_name VARCHAR(150) NOT NULL,
    difficulty INT NOT NULL CHECK (difficulty BETWEEN 1 AND 3), -- 1=Easy(1h), 2=Med(1.5h), 3=Hard(2h)
    base_hours DOUBLE NOT NULL,
    mastery DOUBLE DEFAULT 0.0,               -- Range, updated via m_new = 0.7*m_old + 0.3*A
    exam_date DATE NOT NULL,
    exam_weight DOUBLE DEFAULT 1.0,
    repeated_errors INT DEFAULT 0,            -- Tracks consecutive errors for Rule R2
    FOREIGN KEY (student_id) REFERENCES students(student_id) ON DELETE CASCADE
);

-- 3. Quiz Sessions Table (Stores 5-question block behavioral metrics & validation labels)
CREATE TABLE quiz_sessions (
    session_id INT AUTO_INCREMENT PRIMARY KEY,
    student_id INT NOT NULL,
    topic_id INT NOT NULL,
    session_num INT NOT NULL,
    duration_min DOUBLE NOT NULL,
    accuracy DOUBLE NOT NULL,                 -- A = (1/n) * sum(c_i)
    feature_p DOUBLE NOT NULL,                -- 1 - A
    feature_t DOUBLE NOT NULL,                -- Median response time ratio
    feature_r DOUBLE NOT NULL,                -- Retries per question
    feature_h DOUBLE NOT NULL,                -- Hint rate
    feature_f DOUBLE NOT NULL,                -- Session fatigue ratio
    raw_cli DOUBLE NOT NULL,                  -- 0.20 * (P + T + R + H + F)
    smoothed_load DOUBLE NOT NULL,            -- 0.6 * CLI + 0.4 * Load_before
    load_level VARCHAR(20) NOT NULL,          -- Low / Moderate / High
    effort_rating INT CHECK (effort_rating BETWEEN 1 AND 9), -- Pilot validation (every session)
    nasa_tlx_score DOUBLE,                    -- Pilot validation (every 3rd session, 0-100)
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (student_id) REFERENCES students(student_id) ON DELETE CASCADE,
    FOREIGN KEY (topic_id) REFERENCES topics(topic_id) ON DELETE CASCADE
);

-- 4. Study Plans Table (Stores generated daily timetable & fired rules R1-R5)
CREATE TABLE study_plans (
    plan_id INT AUTO_INCREMENT PRIMARY KEY,
    student_id INT NOT NULL,
    plan_date DATE NOT NULL,
    load_level VARCHAR(20) NOT NULL,
    capacity_min INT NOT NULL,
    revision_min INT NOT NULL,
    block_size_min INT NOT NULL,
    fired_rule VARCHAR(255) NOT NULL,         -- Explains why the plan changed (R1-R5)
    schedule_json TEXT NOT NULL,              -- Ordered list of scheduled blocks
    is_completed BOOLEAN DEFAULT FALSE,       -- Tracks task completion rate (RQ2)
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (student_id) REFERENCES students(student_id) ON DELETE CASCADE
);

-- Insert Sample Student & Topics (Matching Table 4 of your paper for instant testing)
INSERT INTO students (name, email, h_max, usual_session_min, current_load, current_load_level, prev_load_level, plan_mode)
VALUES ('Test Student', 'student@example.com', 3.0, 25.0, 0.40, 'Moderate', 'Moderate', 'ADAPTIVE');

INSERT INTO topics (student_id, subject, topic_name, difficulty, base_hours, mastery, exam_date, exam_weight)
VALUES 
(1, 'Math', 'Calculus', 3, 2.0, 0.30, DATE_ADD(CURDATE(), INTERVAL 6 DAY), 1.0),
(1, 'Math', 'Algebra', 2, 1.5, 0.60, DATE_ADD(CURDATE(), INTERVAL 6 DAY), 1.0),
(1, 'Physics', 'Optics', 2, 1.5, 0.40, DATE_ADD(CURDATE(), INTERVAL 3 DAY), 1.0),
(1, 'Physics', 'Waves', 1, 1.0, 0.70, DATE_ADD(CURDATE(), INTERVAL 3 DAY), 1.0);

-- Logins for students and parents (ACC-1, ACC-2, ACC-4).
-- Composite foreign keys stop links to a login of another institute (TEN-7).

ALTER TABLE student
    ADD COLUMN user_id BIGINT NULL,
    ADD CONSTRAINT uq_student_user UNIQUE (institute_id, user_id),
    ADD CONSTRAINT fk_student_user FOREIGN KEY (institute_id, user_id)
        REFERENCES user_account (institute_id, id);

ALTER TABLE parent
    ADD COLUMN user_id BIGINT NULL,
    ADD CONSTRAINT uq_parent_user UNIQUE (institute_id, user_id),
    ADD CONSTRAINT fk_parent_user FOREIGN KEY (institute_id, user_id)
        REFERENCES user_account (institute_id, id);

-- People registered before this version get a login too. They ask for a code to set their password.
INSERT INTO user_account (institute_id, username, full_name, role, mobile, language, status, created_at, updated_at)
SELECT s.institute_id, LOWER(s.student_no), s.full_name, 'STUDENT',
       COALESCE(s.mobile, (SELECT p.mobile
                           FROM student_parent l
                           JOIN parent p ON p.institute_id = l.institute_id AND p.id = l.parent_id
                           WHERE l.institute_id = s.institute_id AND l.student_id = s.id AND l.is_primary
                           ORDER BY l.id
                           LIMIT 1)),
       'EN', s.status, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)
FROM student s;

UPDATE student s
    JOIN user_account u ON u.institute_id = s.institute_id AND u.role = 'STUDENT' AND u.username = LOWER(s.student_no)
SET s.user_id = u.id;

INSERT INTO user_account (institute_id, username, full_name, role, mobile, language, status, created_at, updated_at)
SELECT p.institute_id, p.mobile, p.full_name, 'PARENT', p.mobile, 'EN',
       IF(EXISTS (SELECT 1
                  FROM student_parent l
                  JOIN student s ON s.institute_id = l.institute_id AND s.id = l.student_id
                  WHERE l.institute_id = p.institute_id AND l.parent_id = p.id AND s.status = 'ACTIVE'),
          'ACTIVE', 'INACTIVE'),
       UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)
FROM parent p;

UPDATE parent p
    JOIN user_account u ON u.institute_id = p.institute_id AND u.role = 'PARENT' AND u.username = p.mobile
SET p.user_id = u.id;

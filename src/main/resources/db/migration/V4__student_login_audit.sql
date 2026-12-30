-- Records the logins that V3 created, because every new account must be in the audit log (AUD-1).
INSERT INTO audit_log (institute_id, actor_id, actor_name, actor_role, action, record_type, record_id, new_values,
                       reason, created_at)
SELECT u.institute_id, NULL, 'ClassLink', 'PLATFORM_ADMIN', 'ACCOUNT_CREATED', 'user_account', u.id,
       JSON_OBJECT('username', u.username, 'role', u.role), 'Login added for a person registered earlier',
       UTC_TIMESTAMP(6)
FROM user_account u
WHERE (EXISTS (SELECT 1 FROM student s WHERE s.institute_id = u.institute_id AND s.user_id = u.id)
    OR EXISTS (SELECT 1 FROM parent p WHERE p.institute_id = u.institute_id AND p.user_id = u.id))
  AND NOT EXISTS (SELECT 1 FROM audit_log a
                  WHERE a.institute_id = u.institute_id AND a.record_type = 'user_account' AND a.record_id = u.id
                    AND a.action = 'ACCOUNT_CREATED');

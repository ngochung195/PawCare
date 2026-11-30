-- Convert any previously archived households to LOCKED status
UPDATE households
SET status = 'LOCKED'
WHERE status = 'ARCHIVED';

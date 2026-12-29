-- 우리 앱이 아니라 카카오에서 연결을 끊은 때(#200). 다시 로그인하면 비운다.
-- 15일이 지나면 UnlinkedCleaner가 탈퇴시킨다. 정지한 계정은 1년 뒤다
ALTER TABLE users ADD COLUMN unlinked_at TIMESTAMPTZ;

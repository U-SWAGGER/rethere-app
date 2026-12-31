import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import { useLocation } from 'react-router';
import { api } from '@/shared/api';
import type { Notification } from '@/shared/api';
import { useAuth } from '@/entities/user';

type Inbox = {
  /** 아직 불러오지 못했으면 undefined */
  list: Notification[] | undefined;
  failed: boolean;
  reload: () => Promise<void>;
  markRead: (ids: number[]) => Promise<void>;
};

const InboxContext = createContext<Inbox | null>(null);

export function useNotifications() {
  return useContext(InboxContext)!;
}

// 머리말의 종과 알림 화면이 같은 목록을 쓴다. 화면을 옮길 때마다 새로 온 것이 있는지 본다
export function NotificationProvider({ children }: { children: ReactNode }) {
  const { me } = useAuth();
  const memberId = me?.joined ? me.id : undefined;
  const { pathname } = useLocation();
  const [list, setList] = useState<Notification[]>();
  const [failed, setFailed] = useState(false);

  const reload = useCallback(
    () =>
      api<Notification[]>('/api/notifications').then(
        (latest) => {
          setList(latest);
          setFailed(false);
        },
        () => setFailed(true),
      ),
    [],
  );

  // 로그아웃하거나 다른 사람으로 들어오면 앞사람의 알림을 비운다
  useEffect(() => setList(undefined), [memberId]);
  useEffect(() => {
    if (memberId !== undefined) void reload();
  }, [memberId, pathname, reload]);

  const inbox = useMemo<Inbox>(
    () => ({
      list,
      failed,
      reload,
      markRead: async (ids) => {
        await api('/api/notifications/read', 'POST', { ids });
        setList((old) => old?.map((n) => (ids.includes(n.id) ? { ...n, read: true } : n)));
      },
    }),
    [list, failed, reload],
  );
  return <InboxContext value={inbox}>{children}</InboxContext>;
}

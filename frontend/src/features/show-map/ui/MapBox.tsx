import { useState } from 'react';
import type { ReactNode } from 'react';
import { Button, Icon } from '@/shared/ui';
import { useMapConsent } from '../model/mapConsent';
import type { MapView, OpenMap } from '../model/types';
import { useNaverMap } from '../model/useNaverMap';
import styles from './MapBox.module.css';

type Props = MapView & {
  /** 크기는 부르는 쪽이 정한다 */
  className?: string;
  /** 지도 위에 올릴 것 */
  children: (open: OpenMap) => ReactNode;
};

// 지도 자리. 동의하기 전에는 네이버 지도를 불러오지 않는다
export default function MapBox({ className = '', children, ...view }: Props) {
  const { choice, choose, cancel } = useMapConsent();
  const [failed, setFailed] = useState(false);

  return (
    <div className={`${styles.box} ${className}`}>
      {choice === 'yes' && (
        <>
          {failed ? (
            <Failed onRetry={() => setFailed(false)} />
          ) : (
            <Opened {...view} onFail={() => setFailed(true)}>
              {children}
            </Opened>
          )}
          <Cancel cancel={cancel} />
        </>
      )}
      {choice === 'no' && (
        <div className={styles.ask}>
          <strong>지도 없이 보고 있어요</strong>
          <p>지도를 열면 이용 정보가 네이버에 전달돼요.</p>
          <Button onClick={() => choose('yes')}>동의하고 지도 보기</Button>
        </div>
      )}
      {choice === null && (
        <div className={styles.ask}>
          <strong>네이버 지도로 위치를 보여 드려요</strong>
          <p>
            지도를 열면 IP 주소, 브라우저 정보, 지도에서 본 위치가 네이버와 네이버 클라우드에 전달돼 지도를 운영하고 품질을
            높이는 데 쓰여요. 동의하지 않아도 장소 정보는 모두 볼 수 있어요.
          </p>
          <Button look="ink" onClick={() => choose('yes')}>
            동의하고 지도 보기
          </Button>
          <Button onClick={() => choose('no')}>지도 없이 보기</Button>
        </div>
      )}
    </div>
  );
}

function Failed({ onRetry }: { onRetry: () => void }) {
  return (
    <div className={styles.ask} role="alert">
      <strong>지도를 불러오지 못했어요</strong>
      <p>인터넷 연결을 확인하고 다시 시도해 주세요. 장소 정보는 그대로 볼 수 있어요.</p>
      <Button onClick={onRetry}>다시 불러오기</Button>
    </div>
  );
}

function Cancel({ cancel }: { cancel: () => Promise<void> }) {
  const [failed, setFailed] = useState(false);
  return (
    <div className={styles.cancel}>
      <button
        type="button"
        onClick={() => {
          setFailed(false);
          cancel().catch(() => setFailed(true));
        }}
      >
        지도 동의 취소
      </button>
      {failed && <span role="alert">취소하지 못했어요. 잠시 뒤에 다시 눌러 주세요.</span>}
    </div>
  );
}

function Opened({ children, onFail, ...view }: Omit<Props, 'className'> & { onFail: () => void }) {
  const { box, open } = useNaverMap(view, onFail);
  const zoom = (by: number) => open?.map.setZoom(open.map.getZoom() + by, true);

  return (
    <>
      <div ref={box} className={styles.map} role="application" aria-label="촬영지 지도" />
      {open ? (
        <>
          {children(open)}
          <div className={styles.zoom}>
            <button type="button" onClick={() => zoom(1)} aria-label="지도 크게">
              <Icon name="plus" size={19} />
            </button>
            <button type="button" onClick={() => zoom(-1)} aria-label="지도 작게">
              <Icon name="minus" size={19} />
            </button>
          </div>
        </>
      ) : (
        <p className={styles.wait} role="status">
          지도를 불러오고 있어요.
        </p>
      )}
    </>
  );
}

import { useEffect, useRef, useState } from 'react';
import type { TripDetail } from '../api';
import { countDays, dayOf, monthDay, period } from '../dates';
import { drawItinerary, placesText } from '../itineraryImage';
import type { Itinerary } from '../itineraryImage';
import { namesToShare } from '../route';

// 이미지로 저장 창. 저장될 그림을 그대로 보여준다. 내려받기가 막힌 앱 안의 브라우저에서도 그림을 길게 눌러 저장할 수 있다
export default function ItineraryImageDialog({ trip: detail, onClose }: { trip: TripDetail; onClose: () => void }) {
  const ref = useRef<HTMLDialogElement>(null);
  const [url, setUrl] = useState<string>();
  const [failed, setFailed] = useState(false);
  const trip: Itinerary = {
    title: detail.title,
    period: period(detail.startDate, detail.endDate),
    days: Array.from({ length: countDays(detail.startDate, detail.endDate) }, (_, i) => ({
      date: monthDay(dayOf(detail.startDate, i + 1)),
      places: namesToShare(detail.places, i + 1),
    })),
  };
  // 부모가 다시 그려져도 내용이 같으면 그림을 새로 만들지 않는다
  const content = JSON.stringify(trip);

  useEffect(() => {
    if (!ref.current?.open) ref.current?.showModal();
  }, []);

  useEffect(() => {
    let open = true;
    let made: string | undefined;
    setUrl(undefined);
    setFailed(false);
    drawItinerary(JSON.parse(content)).then(
      (blob) => {
        if (open) setUrl((made = URL.createObjectURL(blob)));
      },
      () => open && setFailed(true),
    );
    return () => {
      open = false;
      if (made) URL.revokeObjectURL(made);
    };
  }, [content]);

  return (
    <dialog ref={ref} className="dlg" aria-label="이미지로 저장" onClose={onClose}>
      <div
        style={{
          marginBottom: '14px',
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'flex-start',
          gap: '12px',
        }}
      >
        <h2 className="h2" style={{ fontSize: '23px' }}>
          이미지로 저장
        </h2>
        <button
          type="button"
          className="ib"
          style={{ flex: 'none', margin: '-6px -8px 0 0' }}
          onClick={() => ref.current?.close()}
          aria-label="닫기"
        >
          <svg
            width="22"
            height="22"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            strokeWidth="1.8"
            strokeLinecap="round"
            strokeLinejoin="round"
            aria-hidden="true"
          >
            <path d="M6 6l12 12M18 6 6 18" />
          </svg>
        </button>
      </div>
      {failed ? (
        <p role="alert" className="bad">
          그림을 만들지 못했어요. 화면을 갈무리해 주세요.
        </p>
      ) : (
        <div className="imc" role="group" aria-label="저장할 그림" tabIndex={0}>
          {url && (
            <img
              src={url}
              alt={[
                `${trip.title}, ${trip.period}`,
                ...trip.days.map((d, i) => `${i + 1}일 ${d.date}: ${placesText(d.places)}`),
              ].join('. ')}
            />
          )}
        </div>
      )}
      {url ? (
        <a className="btn pri" style={{ width: '100%', marginTop: '16px' }} href={url} download={`${trip.title}.png`}>
          저장하기
        </a>
      ) : (
        !failed && (
          <p role="status" className="sub" style={{ marginTop: '16px' }}>
            그림을 만들고 있어요.
          </p>
        )
      )}
      <p className="cap" style={{ marginTop: '10px' }}>
        날짜별 장소만 담아요. 정산과 메모는 넣지 않아요.
        {url && ' 저장되지 않으면 그림을 길게 눌러 저장해 주세요.'}
      </p>
    </dialog>
  );
}

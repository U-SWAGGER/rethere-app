import { GroupedPins } from '@/widgets/place-map';
import { MapBox } from '@/features/show-map';
import { KOREA, KOREA_ZOOM, useMapView } from '../model/useMapView';
import ChosenCard from './ChosenCard';
import { MyMark, Ready } from './MapParts';
import styles from './MapView.module.css';
import Rows from './Rows';
import Tools from './Tools';

// 지도와 장소 목록
export function MapView() {
  const v = useMapView();

  return (
    <div className={styles.page} data-v={v.view}>
      <title>지도 | Re:There</title>
      <section className={styles.panel} aria-label="촬영지 목록">
        <Tools v={v} />
        <Rows v={v} />
      </section>
      <div className={styles.side}>
        <MapBox className={styles.map} center={KOREA} zoom={KOREA_ZOOM}>
          {(opened) => (
            <>
              <Ready open={opened} onChange={v.setOpen} />
              <GroupedPins open={opened} pins={v.pins} selected={v.chosen?.placeId} onSelect={v.select} />
              {v.here && <MyMark open={opened} here={v.here} />}
              {v.chosen && <ChosenCard place={v.chosen} onClose={() => v.select(undefined)} />}
            </>
          )}
        </MapBox>
      </div>
    </div>
  );
}

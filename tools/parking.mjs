// 전국주차장정보표준데이터를 Flyway에 넣을 SQL로 바꾼다 (#58). 서버는 이것을 부르지 않는다. 데이터를 새로 받았을 때 사람이 돌린다.
//
//   node tools/parking.mjs <표준데이터.json> <받은 날> <만들 V…__parking_data.sql>
//
// https://www.data.go.kr/data/15012896/standard.do 에서 JSON으로 받는다. 받은 파일은 저장소에 넣지 않는다.
import { readFileSync, writeFileSync } from 'node:fs';
import { pathToFileURL } from 'node:url';

/** 표준데이터에서 쓸 수 있는 공영주차장만 남긴다. 좌표가 없거나 우리나라 밖이거나, 방문자가 쓸 수 없는 거주자우선이면 뺀다. 이름과 자리가 같은 것은 하나로 본다 */
export function publicLots(records) {
  const lots = new Map();
  for (const r of records) {
    const at = [Number(r.위도), Number(r.경도)];
    const name = (r.주차장명 ?? '').trim();
    if (name.includes('거주자') || r.특기사항 === '거주자주차제 전용') continue;
    if (r.주차장구분 !== '공영' || !name || !(at[0] > 33 && at[0] < 39 && at[1] > 124 && at[1] < 132)) continue;
    const address = (r.소재지도로명주소 || r.소재지지번주소 || '').trim() || null;
    lots.set(`${name} ${at.map((v) => v.toFixed(5))}`, { name, address, at });
  }
  return [...lots.values()];
}

const text = (v) => (v === null ? 'NULL' : `'${v.replaceAll("'", "''")}'`);

export function sql(lots, receivedOn) {
  if (!lots.length) throw new Error('공영주차장이 하나도 없다');
  const rows = lots.map(
    (l) => `  (${text(l.name)}, ${text(l.address)}, ${l.at[0].toFixed(6)}, ${l.at[1].toFixed(6)}, '${receivedOn}')`,
  );
  return `-- tools/parking.mjs가 만들었다. 직접 고치지 않는다
-- 전국주차장정보표준데이터의 공영주차장 (https://www.data.go.kr/data/15012896/standard.do), ${receivedOn}에 받음
INSERT INTO parking_lots (name, address, latitude, longitude, received_on) VALUES
${rows.join(',\n')};
`;
}

if (import.meta.url === pathToFileURL(process.argv[1] ?? '').href) {
  const [from, receivedOn, to] = process.argv.slice(2);
  if (!to || !/^\d{4}-\d\d-\d\d$/.test(receivedOn)) throw new Error('쓰는 법은 파일 맨 위에 있다');
  const { records } = JSON.parse(readFileSync(from, 'utf8'));
  const lots = publicLots(records);
  writeFileSync(to, sql(lots, receivedOn));
  console.log(`${records.length}줄 가운데 공영주차장 ${lots.length}곳을 넣었다`);
}

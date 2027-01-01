// 본 측정 전에 회원, 여행, 일행을 만든다. 모두 진짜 API로 한다: node prepare.mjs <mode>
import { writeFileSync } from 'node:fs';
import { Member } from './client.mjs';
import { plan, watchedTrip } from './plan.js';

const p = plan(process.argv[2]);
const TRIPS = 50; // 실시간 연결만 따로 볼 때의 "서로 다른 여행" 수
const TOGETHER = 10; // "같은 여행"의 일행 수. 코드로 부르는 것은 하루에 10번까지다
const SIZE = 8; // 여행에 처음부터 담아 두는 장소의 수

const members = [];
for (let i = 1; i <= TRIPS; i++) {
  const member = new Member();
  await member.login(i);
  await member.must('POST', '/api/signup', { nickname: `부하${i}`, ageOver14: true, terms: true, privacy: true });
  members.push(member);
}

// 답이 맞는지 견줄 값
const works = [];
const first = await members[0].must('GET', '/api/works');
for (let page = 1; page <= first.pages; page++) works.push(...(await members[0].must('GET', `/api/works?page=${page}`)).items);
const places = (await members[0].must('GET', '/api/places')).items.map(({ placeId, name }) => ({ id: placeId, name }));
const addable = [];
for (const place of places) {
  const detail = await members[0].must('GET', `/api/places/${place.id}`);
  if (detail.addable && detail.visitState !== 'GONE') addable.push(place.id);
}

const trip = async (owner, title, size) => {
  const { id } = await owner.must('POST', '/api/trips', { title, startDate: '2027-03-02', endDate: '2027-03-04' });
  for (let i = 0; i < size; i++) await owner.must('POST', `/api/trips/${id}/places`, { placeId: addable[i], day: 1 + (i % 3), confirmed: true });
  return id;
};
const join = async (owner, id, guest) => {
  const { code } = await guest.must('GET', '/api/friends');
  await owner.must('POST', `/api/trips/${id}/invites`, { code });
  await guest.must('POST', `/api/trips/${id}/invites/me/accept`);
};

// 섞어서 재는 시험: 고치는 사람마다 여행 하나. 함께 보는 사람은 그 가운데 몇 개의 일행이다
const edits = [];
for (let i = 0; i < p.maxEdit; i++) edits.push({ id: await trip(members[i], `섞기 ${i + 1}`, SIZE), owner: i, members: 1 });
const watchers = [];
for (let i = 0; i < p.maxWatch; i++) {
  const member = p.maxEdit + i;
  const target = edits[watchedTrip(i)];
  await join(members[target.owner], target.id, members[member]);
  target.members++;
  watchers.push({ member, trip: watchedTrip(i) });
}

// 실시간 연결만 보는 시험: 일행이 많은 여행 하나와, 혼자인 여행 여러 개
const together = { id: await trip(members[TRIPS - 1], '같은 여행', SIZE), members: [TRIPS - 1] };
for (let i = 0; i < TOGETHER - 1; i++) {
  const guest = TRIPS - 2 - i;
  await join(members[TRIPS - 1], together.id, members[guest]);
  together.members.push(guest);
}
const apart = [];
for (let i = 0; i < TRIPS; i++) apart.push({ id: await trip(members[i], `다른 여행 ${i + 1}`, 1), member: i });

// 만들면서 쓴 회원의 쿠키가 본 측정의 로그인이다
writeFileSync('/out/prepared.json', JSON.stringify({
  cookies: members.map((m) => m.cookies), works: works.filter((w) => w.placeCount > 0).map(({ id, title, placeCount }) => ({ id, title, placeCount })),
  total: first.total, pages: first.pages, places, addable, size: SIZE, edits, watchers, together, apart,
}));
console.log(`회원 ${members.length}명, 여행 ${edits.length + 1 + apart.length}개, 작품 ${works.length}편, 장소 ${places.length}곳`);

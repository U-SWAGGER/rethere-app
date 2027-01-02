import { expect, test } from '@playwright/test';

// 시연 흐름: 작품 → 지도 → 장소 → 일정에 담기 → 리뷰 → 여행 기록 (#247)
// 화면의 모양이 바뀌어도 덜 깨지게 단추의 이름과 글로 찾는다. 지도 그림은 외부 서비스라 옆의 목록으로 본다
const PLACE = '영진해변';
const TRIP = '겨울 바다 여행';
const STORY = '파도 소리를 들으며 한참 걸었어요.';

test('작품에서 찾은 곳에 다녀와 여행 기록을 남긴다', async ({ page, browser }) => {
  const errors = [];
  page.on('pageerror', (e) => errors.push(e.message));
  page.on('response', (r) => r.status() >= 500 && errors.push(`${r.status()} ${r.url()}`));
  const button = (name) => page.getByRole('button', { name, exact: true });
  const link = (name) => page.getByRole('link', { name, exact: true });

  await test.step('작품을 찾는다', async () => {
    await page.goto('/works');
    await page.getByLabel('작품 이름으로 찾기').fill('도깨비');
    await expect(page.getByText('작품 1편')).toBeVisible();
    await page.getByRole('main').getByRole('link', { name: /도깨비/ }).click();
    await expect(page.getByRole('heading', { level: 1, name: /도깨비/ })).toBeVisible();
  });

  await test.step('지도 옆의 목록에서 장소를 연다', async () => {
    await link('지도에서 모두 보기').click();
    await button('지도 없이 보기').click();
    await page.getByLabel('촬영지 목록').getByRole('link', { name: PLACE }).click();
    await expect(page.getByRole('heading', { level: 1, name: PLACE })).toBeVisible();
    await expect(page.getByText('아직 다녀온 이야기가 없어요')).toBeVisible();
  });

  await test.step('로그인하고 가입한다', async () => {
    await button('여행에 담기').click();
    await link('카카오 로그인').click();
    await page.getByRole('checkbox', { name: /전체 동의/ }).click();
    await button('동의하고 계속하기').click();
    await page.getByLabel('이름', { exact: true }).fill('은하수산책');
    await button('시작하기').click();
    // 보던 장소로 돌아온다
    await expect(page.getByRole('heading', { level: 1, name: PLACE })).toBeVisible();
  });

  await test.step('새 여행을 만들어 담는다', async () => {
    // 리뷰 안내는 날짜가 지난 곳에만 나와서 어제 다녀온 여행으로 한다
    const yesterday = new Date(Date.now() - 86_400_000).toLocaleDateString('sv-SE', { timeZone: 'Asia/Seoul' });
    await button('여행에 담기').click();
    const dialog = page.getByRole('dialog', { name: '일정에 담기' });
    await dialog.getByLabel('새 여행 이름').fill(TRIP);
    await dialog.getByLabel('가는 날').fill(yesterday);
    await dialog.getByRole('button', { name: '만들고 담기' }).click();
    await dialog.getByRole('link', { name: '여행 보기' }).click();
    await expect(page.getByRole('heading', { level: 1, name: TRIP })).toBeVisible();
    await expect(page.getByText(PLACE).first()).toBeVisible();
  });

  await test.step('여행 기록에서 리뷰를 쓴다', async () => {
    await link('기록').click();
    await expect(page.getByText('아직 모인 기록이 없어요')).toBeVisible();
    await link(`${PLACE} 리뷰 쓰기`).click();
    await button('어제').click();
    await page.getByRole('group', { name: '어떤 작품을 보고 갔나요?' }).getByRole('button', { name: /도깨비/ }).click();
    await button('5점 중 5점').click();
    await button('그대로예요').click();
    await page.getByLabel('글로 남기기').fill(STORY);
    await button('기록 남기기').click();
    await expect(page.getByRole('heading', { name: '기록을 남겼어요' })).toBeVisible();
  });

  await test.step('장소에 리뷰와 확인한 날이 보인다', async () => {
    await link('장소로 돌아가기').click();
    await expect(page.getByText(STORY)).toBeVisible();
    await expect(page.getByText('1일 전 확인됨').first()).toBeVisible();
  });

  await test.step('로그인하지 않은 사람이 기록 링크를 연다', async () => {
    await page.goto('/records/trips');
    await link(`${TRIP} 여행 열기`).click();
    const log = await link('기록').getAttribute('href');
    const guest = await (await browser.newContext()).newPage();
    await guest.goto(log);
    await expect(guest.getByRole('heading', { level: 1, name: TRIP })).toBeVisible();
    await expect(guest.getByText(STORY)).toBeVisible();
  });

  expect(errors, '화면 오류와 5xx').toEqual([]);
});

import assert from 'node:assert/strict';
import { test } from 'node:test';
import { menuOf, tabOf } from '../src/widgets/layout/lib/navigation.ts';

test('머리말은 지금 화면이 속한 메뉴 하나를 표시한다', () => {
  assert.equal(menuOf('/works/7'), 'works');
  assert.equal(menuOf('/places/7'), 'works');
  assert.equal(menuOf('/records'), 'records');
  assert.equal(menuOf('/records/'), 'records');
  assert.equal(menuOf('/records/saved'), 'saved');
  assert.equal(menuOf('/records/trips'), 'trips');
  assert.equal(menuOf('/trips/7/settlement'), 'trips');
  assert.equal(menuOf('/logs/made-up-key'), 'records');
  assert.equal(menuOf('/admin/places'), 'admin');
  assert.equal(menuOf('/'), undefined);
  assert.equal(menuOf('/shared/made-up-key'), undefined);
});

test('하단 탭은 데모에 있는 화면에만 나온다', () => {
  assert.equal(tabOf('/'), 'home');
  assert.equal(tabOf('/works'), 'home');
  assert.equal(tabOf('/works/7'), 'home');
  assert.equal(tabOf('/map'), 'map');
  assert.equal(tabOf('/records/trips'), 'trips');
  assert.equal(tabOf('/me'), 'me');
  assert.equal(tabOf('/records'), 'me');
  assert.equal(tabOf('/records/saved'), 'me');
  for (const path of ['/places/7', '/places/7/review', '/trips/7', '/trips/new', '/join', '/admin/checks', '/shared/k'])
    assert.equal(tabOf(path), undefined, path);
});

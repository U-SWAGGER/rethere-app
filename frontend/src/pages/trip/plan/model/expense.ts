import type { Expense } from '@/shared/api';

// 지출을 적는 칸의 값. 모두 글자이고, 비어 있으면 적지 않은 것이다. payer는 일행 번호다
export type ExpenseForm = { name: string; amount: string; payer: string; date: string; memo: string };
export const EMPTY: ExpenseForm = { name: '', amount: '', payer: '', date: '', memo: '' };

/** 금액 칸에 보여줄 글. 아홉 자리까지다. 붙여 넣은 "12000.00"이 백 배가 되지 않게 소수점부터 버린다 */
export function amountText(input: string) {
  const digits = input.split('.')[0].replace(/\D/g, '').slice(0, 9);
  return digits && (+digits).toLocaleString('ko-KR');
}

export const amountOf = (form: ExpenseForm) => +form.amount.replaceAll(',', '');

/** 저장할 수 없는 까닭. 저장해도 되면 빈 글이다 */
export function problem(form: ExpenseForm) {
  const missing = [!form.name.trim() && '지출 항목', !amountOf(form) && '금액'].filter(Boolean);
  if (!missing.length) return '';
  return `${missing.join('과 ')}을 적어 주세요.`;
}

export const toForm = (e: Expense): ExpenseForm => ({
  name: e.name,
  amount: amountText(String(e.amount)),
  payer: e.payerId === null ? '' : String(e.payerId),
  date: e.spentOn ?? '',
  memo: e.memo ?? '',
});

export const toBody = (form: ExpenseForm) => ({
  name: form.name.trim(),
  amount: amountOf(form),
  payerId: form.payer ? +form.payer : null,
  spentOn: form.date || null,
  memo: form.memo.trim() || null,
});

/** 고친 값만 고른다. 그사이 다른 일행이 고친 값을 옛 값으로 덮어쓰지 않는다 */
export function changes(before: Expense, form: ExpenseForm) {
  const old = toBody(toForm(before));
  return Object.fromEntries(Object.entries(toBody(form)).filter(([key, value]) => value !== old[key as keyof typeof old]));
}

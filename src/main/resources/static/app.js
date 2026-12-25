'use strict';

const $ = (id) => document.getElementById(id);
const input = $('html');
const samples = {
  shop: `<!doctype html>
<html lang="ru">
<head>
  <meta charset="utf-8">
  <title>Север · Студия керамики</title>
  <meta name="viewport"
        content="width=device-width">
</head>
<body>
  <main>
    <h1>Керамика ручной работы</h1>
    <img src="cup.jpg">
    <p>Летняя коллекция посуды.</p>
  </main>
</body>
</html>`,
  blog: `<!doctype html>
<html lang="ru">
<head>
  <title>Письма из Карелии</title>
  <meta name="description"
        content="Заметки о северных озёрах">
  <meta name="viewport"
        content="width=device-width">
  <link rel="canonical"
        href="https://example.org/lakes">
</head>
<body>
  <main>
    <h1>Путешествие к Ладоге</h1>
    <img src="lake.jpg" alt="Берег Ладоги">
  </main>
</body>
</html>`,
  empty: '',
};

let report;
let active;
const labels = { all: 'Все', fail: 'Замечания', pass: 'Пройдено' };
const byteLength = () => new TextEncoder().encode(input.value).length;
const maxBytes = 128 * 1024;

function reset() {
  active?.abort();
  active = undefined;
  report = undefined;
  $('results').hidden = true;
  $('download').disabled = true;
  $('submit').disabled = false;
  $('message').hidden = true;
  $('placeholder').hidden = false;
  $('placeholder').textContent = 'Нажмите «Проверить код», чтобы получить отчёт.';
  $('size').textContent =
    (byteLength() / 1024).toLocaleString('ru', { maximumFractionDigits: 2 }) + ' / 128 КиБ';
  const lines = input.value.length > maxBytes ? 0 : input.value.split('\n').length;
  $('lines').textContent = Array.from({ length: lines }, (_, i) => i + 1).join('\n');
  $('lines').scrollTop = input.scrollTop;
}

function render(filter, expand = false) {
  const values = {
    all: report.checks,
    fail: report.checks.filter((row) => !row.passed),
    pass: report.checks.filter((row) => row.passed),
  };
  for (const button of $('filters').children) {
    const key = button.dataset.filter;
    button.textContent = labels[key] + ' ' + values[key].length;
    button.setAttribute('aria-pressed', String(key === filter));
  }
  $('items').replaceChildren();
  if (!values[filter].length) $('items').textContent = 'В этом разделе пока нет результатов.';
  for (const row of values[filter]) {
    const item = document.createElement('details');
    const summary = document.createElement('summary');
    const mark = document.createElement('span');
    const group = document.createElement('small');
    const detail = document.createElement('p');
    item.className = row.passed ? 'pass' : 'fail';
    mark.textContent = row.passed ? '✓' : '!';
    mark.setAttribute('aria-label', row.passed ? 'Пройдено' : 'Замечание');
    mark.setAttribute('role', 'img');
    group.textContent = row.group;
    summary.append(mark, row.label, group);
    detail.textContent = row.detail;
    item.append(summary, detail);
    item.open = expand && !row.passed;
    $('items').append(item);
  }
}

async function audit() {
  reset();
  let error;
  if (!input.value.trim()) error = 'Вставьте HTML-код или выберите пример.';
  else if (byteLength() > maxBytes) error = 'Размер HTML превышает 128 КиБ. Уменьшите объём кода.';
  if (error) {
    $('message').textContent = error;
    $('message').hidden = false;
    input.focus();
    return;
  }
  const controller = new AbortController();
  active = controller;
  $('submit').disabled = true;
  $('placeholder').textContent = 'Проверяем разметку…';
  try {
    const response = await fetch('/api/audit', {
      method: 'POST',
      headers: { 'Content-Type': 'text/plain;charset=UTF-8' },
      body: input.value,
      signal: controller.signal,
    });
    if (!response.ok) throw new Error('HTTP ' + response.status);
    const result = await response.json();
    if (active !== controller) return;
    report = result;
    $('placeholder').hidden = true;
    $('results').hidden = false;
    $('download').disabled = false;
    const { passed, total } = report;
    $('score').textContent = passed + '/' + total;
    $('score').parentElement.style.setProperty('--progress', (passed / total) * 360 + 'deg');
    $('headline').textContent =
      passed === total ? 'Все проверки пройдены' : 'Пройдено ' + passed + ' из ' + total;
    $('note').textContent =
      passed === total ? 'Базовые правила соблюдены.' : 'Требуют внимания — ' + (total - passed);
    render(passed === total ? 'all' : 'fail', true);
  } catch {
    if (active !== controller) return;
    $('placeholder').textContent =
      'Не удалось получить отчёт. Проверьте подключение к локальному серверу и повторите проверку.';
  } finally {
    if (active === controller) $('submit').disabled = false;
  }
}

function loadSample(key) {
  input.value = samples[key];
  input.scrollTop = input.scrollLeft = 0;
  $('sample').value = key;
  if (key === 'empty') {
    reset();
    input.focus();
  } else audit();
}

$('editor').addEventListener('submit', (event) => {
  event.preventDefault();
  audit();
});
input.addEventListener('input', () => {
  $('sample').value = '';
  reset();
});
input.addEventListener('scroll', () => {
  $('lines').scrollTop = input.scrollTop;
});
input.addEventListener('keydown', (event) => {
  if ((event.ctrlKey || event.metaKey) && event.key === 'Enter') {
    event.preventDefault();
    audit();
  }
});
$('sample').addEventListener('change', (event) => loadSample(event.target.value));
$('clear').addEventListener('click', () => loadSample('empty'));
$('info').addEventListener('click', () => $('about').showModal());
$('filters').addEventListener('click', (event) => {
  if (event.target.dataset.filter) render(event.target.dataset.filter);
});
$('download').addEventListener('click', () => {
  if (!report) return;
  const file = new Blob([JSON.stringify(report, null, 2)], { type: 'application/json' });
  const link = document.createElement('a');
  link.href = URL.createObjectURL(file);
  link.download = 'pagecheck.json';
  link.click();
  setTimeout(() => URL.revokeObjectURL(link.href), 5000);
});
loadSample('shop');

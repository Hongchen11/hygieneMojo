// small extras for all pages. everything stays readable without them

const article = document.querySelector('.md-content__inner');

if (article) {
  const bar = document.createElement('div');
  bar.className = 'progress';
  document.body.append(bar);
  const move = () => {
    const room = document.documentElement.scrollHeight - innerHeight;
    bar.style.transform = `scaleX(${room > 80 ? Math.min(scrollY / room, 1) : 0})`;
  };
  addEventListener('scroll', move, { passive: true });
  addEventListener('resize', move);
  move();
}

// the pages of the rules start with "Severity: ERROR · Default: on · Validator: ..."
const facts = article?.querySelector('h1 + p');
if (facts?.textContent.startsWith('Severity:')) {
  const list = document.createElement('ul');
  list.className = 'facts';
  for (const part of facts.innerHTML.split(' · ')) {
    const item = document.createElement('li');
    item.innerHTML = part.replaceAll('strong>', 'b>');
    if (item.textContent.startsWith('Severity:')) item.className = item.textContent.includes('ERROR') ? 'error' : 'warning';
    list.append(item);
  }
  facts.replaceWith(list);

  for (const [id, name] of [['reported', 'stopped'], ['not-reported', 'passed']]) {
    const title = document.getElementById(id);
    title?.classList.add('verdict', `verdict--${name}`);
    for (let next = title?.nextElementSibling; next && next.tagName !== 'H2'; next = next.nextElementSibling) {
      if (next.matches('pre, .highlight')) next.classList.add(name);
    }
  }
}

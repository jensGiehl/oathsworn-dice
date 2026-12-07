const $ = selector => document.querySelector(selector);
const code = location.pathname.match(/^\/spiel\/(\d{4})\/?$/)?.[1];
const content = $('#content');
const colors = {WHITE:'Weiß', YELLOW:'Gelb', RED:'Rot', BLACK:'Schwarz'};
const faces = {WHITE:[1,1,2,0,0,2], YELLOW:[1,2,3,0,0,3], RED:[2,3,3,0,0,4], BLACK:[3,3,4,0,0,5]};
const paths = {
  crown:'M3 7l4 4 5-7 5 7 4-4-2 12H5z M6 16h12',
  group:'M16 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2 M14 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0 M17 4a4 4 0 0 1 0 7 M21 21v-2a4 4 0 0 0-3-4',
  plus:'M12 5v14 M5 12h14', arrow:'M4 12h15m-6-6 6 6-6 6'
};
const icon = name => `<svg class="icon" viewBox="0 0 24 24" aria-hidden="true"><path d="${paths[name]}"/></svg>`;
const esc = value => String(value).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
let state, busy = false, recovering = false, playing = false, noticeTimer;
const queue = [];
const clock = new Intl.DateTimeFormat('de-DE',{hour:'2-digit',minute:'2-digit'});

function tell(message) {
  const box = $('#notice');
  const dialog = document.querySelector('dialog[open]');
  (dialog || document.body).append(box);
  box.textContent = message;
  box.hidden = false;
  clearTimeout(noticeTimer);
  noticeTimer = setTimeout(() => box.hidden = true, 5000);
}

async function api(url, data) {
  const options = data === undefined ? {cache:'no-store'} : {
    method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify(data)
  };
  const response = await fetch(url, options);
  if (response.status === 204) return null;
  const body = await response.json();
  if (!response.ok) throw Object.assign(new Error(body.message || 'Die Anfrage ist fehlgeschlagen.'),{status:response.status});
  return body;
}

function die(d) {
  return `<span class="die ${d.color.toLowerCase()}" aria-label="${colors[d.color]} ${d.value ?? ''}${d.critical ? ' KRIT' : ''}">${d.value ?? '◇'}${d.critical ? '<small>KRIT</small>' : ''}</span>`;
}

function reference() {
  return `<div class="ref-list">${Object.entries(faces).map(([color,values]) => `<div class="tier">${die({color,value:values[5]})}<div><strong>${colors[color]}</strong><small>KRIT ${values[5]}</small></div></div>`).join('')}</div>`;
}
$('#rule-dice').innerHTML = Object.entries(faces).map(([color, values]) => `<div><strong>${colors[color]}</strong> · ${values.slice(0,5).join(' · ')} · ${values[5]} KRIT</div>`).join('');
$('#rules-open').onclick = () => $('#rules').showModal();
document.querySelectorAll('.close-x').forEach(button => button.onclick = () => button.closest('dialog').close());

function joinForm(fixedCode) {
  return `<form class="join-form"><div class="form-grid"><label>Spielcode<input class="form-control" name="code" inputmode="numeric" pattern="[0-9]{4}" maxlength="4" placeholder="0000" title="Vier Ziffern" ${fixedCode ? `value="${fixedCode}" readonly` : ''} required></label><label>Dein Name<input class="form-control" name="name" autocomplete="nickname" maxlength="40" placeholder="Spielername" required></label></div><button class="btn gold-btn" type="submit">Spiel beitreten ${icon('arrow')}</button></form>`;
}

function lobby(invitation = false) {
  const joinCard = `<section class="panel lobby-card"><span class="card-icon gold">${icon('group')}</span><h2>Spiel beitreten</h2><p>${invitation ? 'Nimm mit deinem Namen am Spieltisch Platz.' : 'Mit dem vierstelligen Code an einem Spiel teilnehmen.'}</p>${joinForm(invitation ? code : null)}</section>`;
  if (invitation) {
    $('.hero h1').textContent = `Spieltisch ${code}`;
    $('.hero p').textContent = 'Du bist eingeladen, mitzuspielen.';
    content.innerHTML = `<div class="lobby-grid">${joinCard}</div>`;
    return;
  }
  content.innerHTML = `<div class="lobby-grid"><section class="panel lobby-card"><span class="card-icon">${icon('crown')}</span><h2>Spiel erstellen</h2><p>Leite eine Runde, lade deine Gruppe ein und verwalte ihre Proben.</p><button class="btn primary" data-create>${icon('plus')} Spiel erstellen</button></section>${joinCard}</div><section class="reference"><h2>Die Würfelstufen</h2>${reference()}</section>`;
}

function room() {
  $('.hero').classList.add('room-hero');
  $('.hero h1').textContent = `Spieltisch ${code}`;
  $('.hero p').innerHTML = `<span id="role"></span><button class="copy-link" data-copy>Einladungslink kopieren</button>`;
  $('#role').textContent = state.admin ? 'Spielleitung' : `Du spielst als ${state.players.find(p => p.id === state.me).name}`;
  content.innerHTML = `<div class="room-grid"><div class="stack"><section class="panel"><div id="trial"></div><div id="replay" aria-live="polite"></div></section><section class="panel"><div class="section-head"><h2>Protokoll</h2><small id="live" role="status">Live</small></div><ol class="activity" id="log" aria-label="Neueste Aktivität zuerst"></ol></section></div><section class="panel"><div class="section-head"><h2>Spieler</h2><small id="count"></small></div><div id="players"></div></section></div>`;
}

function stat(player,label,action,value,limit) {
  const adjust = (delta,symbol) => `<button class="mini" data-action="${action}" data-player="${player.id}" data-amount="${delta}" aria-label="${esc(player.name)}: ${label} ${delta > 0 ? 'erhöhen' : 'verringern'}" ${(delta < 0 && !value) || (delta > 0 && value === limit) ? 'disabled' : ''}>${symbol}</button>`;
  return `<div class="stat"><span>${label}</span><span class="row-actions">${state.admin ? adjust(-1,'−') : ''}<b>${value}${limit === 6 ? ' / 6' : ''}</b>${state.admin ? adjust(1,'+') : ''}</span></div>`;
}

function drawPlayers() {
  $('#count').textContent = String(state.players.length);
  $('#players').innerHTML = state.players.map(p => `<article class="player-row"><strong>${esc(p.name)}${p.id === state.me ? ' · Du' : ''}</strong>${stat(p,'♥ Lebenspunkte','HEALTH',p.health,6)}${stat(p,'↻ Re-Roll','REROLL_TOKEN',p.rerolls)}${stat(p,'⇈ Aufwertung','UPGRADE_TOKEN',p.upgrades)}</article>`).join('') || '<p class="empty">Noch keine Spieler am Tisch. Teile den Einladungslink mit deiner Gruppe.</p>';
}

function pool(t, owner, bonus = false) {
  const p = state.players.find(player => player.id === t.playerId);
  return (bonus ? t.bonus : t.pool).map((d,i) => {
    const upgrade = !bonus && owner && t.phase === 'PREPARING' && d.color !== 'BLACK' && (t.upgradeSteps || p.upgrades);
    const reroll = owner && t.phase !== 'PREPARING' && !d.critical && (t.freeRerolls || p.rerolls);
    if (!upgrade && !reroll) return die(d);
    const label = upgrade ? '⇈ Aufwerten' : '↻ Re-Roll';
    return `<button class="die-choice" data-action="${upgrade ? 'UPGRADE' : bonus ? 'REROLL_BONUS' : 'REROLL'}" data-index="${i}" aria-label="${bonus ? 'Bonuswürfel' : 'Würfel'} ${i+1}, ${colors[d.color]}, ${label}">${die(d)}<span>${label}</span></button>`;
  }).join('');
}

function drawTrial() {
  const t = state.trial;
  if (!t) {
    $('#trial').innerHTML = `<div class="section-head"><h2>Würfelprobe</h2>${state.admin ? `<button class="outline" data-setup ${state.players.length ? '' : 'disabled'}>+ Probe erstellen</button>` : ''}</div><p class="empty">Aktuell läuft keine Probe.</p>`;
    return;
  }
  const preparing = t.phase === 'PREPARING', owner = t.playerId === state.me;
  const outcomeClass = {'Erfolg':'success', 'Fehlschlag':'failure', 'Zielstärke verfehlt':'missed'}[t.outcome] || '';
  $('#trial').innerHTML = `<div class="section-head"><h2 class="trial-name">Probe für ${esc(t.name)}</h2></div>
    <div class="status-line"><span class="phase ${outcomeClass}">${esc(t.outcome)}</span><strong>${t.target ? `Zielstärke ${t.target}` : 'Ohne Zielstärke'}</strong></div>
    <p class="mt-2 mb-0">Freie Re-Rolls <b>${t.freeRerolls}</b> · Aufwertungsschritte <b>${t.upgradeSteps}</b></p>
    ${owner && preparing ? '<small>Werte einzelne Würfel mit ⇈ auf. Sind die freien Schritte verbraucht, löst der nächste Schritt einen Token ein.</small>' : ''}
    <div class="tray"><h3>Würfelpool</h3><div class="dice-row">${pool(t,owner) || '<span>Noch keine Würfel.</span>'}</div>
    ${t.bonus.length ? `<h3>KRIT-Bonus</h3><div class="dice-row">${pool(t,owner,true)}</div>` : ''}</div>
    ${preparing ? '' : `<p class="result">Gesamtwert ${t.total}</p>`}
    <div class="bar-actions">${owner && preparing ? `<button class="outline" data-action="WHITE" data-amount="1">+ Weißer Würfel</button><button class="outline" data-action="REMOVE_WHITE" ${t.pool.some(d => d.color === 'WHITE') ? '' : 'disabled'}>− Weißer Würfel</button><button class="btn primary" data-action="ROLL" ${t.pool.length ? '' : 'disabled'}>Alle würfeln</button>` : ''}
    ${state.admin ? '<button class="outline" data-action="FINISH">Probe beenden</button>' : ''}</div>`;
}

function animateRolls(events) {
  queue.push(...events.filter(e => e.roll.length));
  if (playing || !queue.length) return;
  playing = true;
  function showNext() {
    const e = queue.shift();
    const box = $('#replay');
    if (!box || !e) {
      if (box) box.replaceChildren();
      playing = false;
      return;
    }
    const label = e.message.startsWith('KRIT-Bonus') ? 'KRIT-Bonuswurf' : 'Würfelwurf';
    box.innerHTML = `<div class="tray"><h3>${label}</h3><div class="dice-row">${e.roll.map(die).join('')}</div></div>`;
    setTimeout(showNext, 1000);
  }
  showNext();
}

function apply(next) {
  if (!next || (state && next.version <= state.version)) return;
  const first = !state;
  const events = next.history.filter(e => e.id > (state?.version ?? 0));
  state = next;
  if (first) room();
  drawPlayers();
  drawTrial();
  $('#log').insertAdjacentHTML('afterbegin',events.toReversed().map(e => `<li><time datetime="${esc(e.time)}">${clock.format(new Date(e.time))}</time><span>${esc(e.message)}</span></li>`).join(''));
  if (!first) animateRolls(events);
}

async function watch() {
  while (state) {
    try {
      const next = await api(`/api/spiele/${code}?after=${state.version}`);
      if (next?.join) { location.reload(); return; }
      apply(next);
      $('#live').textContent = 'Live';
      recovering = false;
    } catch (error) {
      if (error.status === 404) { unavailable(error.message); return; }
      recovering = true;
      $('#live').textContent = 'Verbindung wird aufgebaut …';
      await new Promise(resolve => setTimeout(resolve,1500));
    }
  }
}

async function act(payload) {
  if (recovering) throw new Error('Die Verbindung zum Spieltisch wird wiederhergestellt.');
  apply(await api(`/api/spiele/${code}/aktionen`,{version:state.version,...payload}));
}

async function once(operation) {
  if (busy) return;
  busy = true;
  try { await operation(); } catch (error) { tell(error.message); } finally { busy = false; }
}

document.addEventListener('click', event => {
  const btn = event.target.closest('button');
  if (!btn) return;
  if (btn.hasAttribute('data-create')) once(async () => { const game = await api('/api/spiele',{}); location.assign(`/spiel/${game.code}`); });
  if (btn.hasAttribute('data-copy')) {
    const url = `${location.origin}/spiel/${code}`;
    if (navigator.clipboard) navigator.clipboard.writeText(url).then(()=>tell('Einladungslink kopiert.'),()=>prompt('Einladungslink zum Kopieren',url));
    else prompt('Einladungslink zum Kopieren',url);
  }
  if (btn.hasAttribute('data-setup')) {
    const form = $('#setup-form');
    form.reset();
    form.elements.playerId.innerHTML = state.players.map(p => `<option value="${p.id}">${esc(p.name)}</option>`).join('');
    $('#setup').showModal();
  }
  if (btn.dataset.action) once(() => act({action:btn.dataset.action, playerId:btn.dataset.player, amount:Number(btn.dataset.amount || 0), index:Number(btn.dataset.index || 0)}));
});

document.addEventListener('submit', event => {
  const form = event.target;
  event.preventDefault();
  const data = Object.fromEntries(new FormData(form));
  if (form.matches('.join-form')) once(async () => {
    const game = await api(`/api/spiele/${data.code}/beitritt`,{name:data.name});
    location.assign(`/spiel/${game.code}`);
  });
  if (form.id === 'setup-form') once(async () => {
    const payload = {action:'START',playerId:data.playerId};
    for (const key of ['target','freeRerolls','freeUpgrades','yellow','red','black']) payload[key] = data[key] === '' ? null : Number(data[key]);
    await act(payload);
    $('#setup').close();
  });
});

function unavailable(message) {
  $('.hero h1').textContent = 'Spieltisch nicht erreichbar';
  $('.hero p').textContent = message;
  content.innerHTML = '<p class="mt-3"><a class="btn primary" href="/">Zur Spielhalle</a> <button class="outline" id="retry">Erneut versuchen</button></p>';
  $('#retry').onclick = () => location.reload();
}

if (!code) lobby();
else {
  try {
    const first = await api(`/api/spiele/${code}`);
    if (first.join) lobby(true);
    else { apply(first); void watch(); }
  } catch (error) { unavailable(error.message); }
}

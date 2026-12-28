// 초대 링크 웹 페이지(개발 스펙 8.5). /i/{code}로 들어오면 공개 미리 보기만 읽어요.
(function () {
  var cfg = window.MUMCHIT || {};
  var m = location.pathname.match(/\/i\/([A-Za-z0-9]{8})\/?$/);
  var code = m ? m[1].toUpperCase() : null;
  var $ = function (id) { return document.getElementById(id); };
  var CRIT = { fewer_opens: '덜 연 사람', goal_days: '목표 지킨 날이 많은 사람', most_reduced: '더 줄인 사람' };
  var store = 'https://play.google.com/store/apps/details?id=app.mumchit' + (code ? '&referrer=' + encodeURIComponent('invite=' + code) : '');
  $('install').href = store;
  $('open').href = location.href;

  function fail(text) {
    $('title').textContent = text;
    $('line').textContent = '보낸 사람에게 새 링크를 받아 보세요.';
    $('open').hidden = true;
  }
  function fact(k, v) {
    var d = document.createElement('div');
    var dt = document.createElement('dt'); dt.textContent = k;
    var dd = document.createElement('dd'); dd.textContent = v;
    d.appendChild(dt); d.appendChild(dd); $('facts').appendChild(d);
  }
  if (!code) return fail('열 수 없는 초대예요');
  if (!cfg.supabaseUrl) { $('title').textContent = '멈칫에서 초대가 왔어요'; return; }

  fetch(cfg.supabaseUrl + '/functions/v1/invite-preview', {
    method: 'POST',
    headers: { 'content-type': 'application/json', apikey: cfg.anonKey, authorization: 'Bearer ' + cfg.anonKey },
    body: JSON.stringify({ code: code })
  }).then(function (r) { return r.ok ? r.json() : null; }).then(function (p) {
    if (!p || !p.valid) return fail('열 수 없는 초대예요');
    var name = p.inviter_nickname || '멈칫 사용자';
    if (p.kind === 'challenge') {
      $('title').textContent = name + '님이 ' + p.days + '일 도전을 보냈어요';
      $('line').textContent = p.app_label + ' 덜 열기' + (p.bet && p.bet.indexOf('preset:') !== 0 ? ', 진 사람이 ' + p.bet : '');
      $('facts').hidden = false;
      fact('기간', p.days + '일, 받은 다음 날부터');
      fact('이기는 기준', CRIT[p.criterion] || '');
    } else {
      $('title').textContent = name + '님이 같이 줄이자고 초대했어요';
      $('line').textContent = '링크를 받은 사람이 앱을 깔면 바로 연결돼요';
      $('open').textContent = '앱에서 같이 하기';
    }
  }).catch(function () { $('title').textContent = '멈칫에서 초대가 왔어요'; });
})();

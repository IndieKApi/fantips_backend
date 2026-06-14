package com.funtip.obs.templates;

public class DonationAlertTemplate {

    public static String build(String streamKey) {

        String html = """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="UTF-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0"/>
          <title>FanTip</title>
          <link href="https://fonts.googleapis.com/css2?family=Bebas+Neue&family=Nunito:wght@400;600;700;800&display=swap" rel="stylesheet"/>
          <style>
            *, *::before, *::after { box-sizing: border-box; margin: 0; padding: 0; }

            body {
              min-height: 100vh;
              display: flex;
              align-items: center;
              justify-content: center;
              background: transparent;
              font-family: 'Nunito', sans-serif;
              overflow: hidden;
            }

            /* ── Card ── */
            .card {
              position: relative;
              z-index: 10;
              width: 380px;
              background: transparent;
              padding: 18px 24px 16px;
              opacity: 0;
              pointer-events: none;
            }

            .card.show {
              opacity: 1;
              pointer-events: auto;
            }

            .card.exit {
              opacity: 1;
              pointer-events: none;
            }

            /* ── Glow pulse ── */
            .glow {
              position: absolute;
              top: 30px;
              left: 30px;
              right: 30px;
              bottom: 30px;
              border-radius: 50px;
              filter: blur(60px);
              opacity: 0;
              z-index: -2;
              background: radial-gradient(circle, rgba(255,180,80,0.5), rgba(255,100,150,0.3), transparent);
            }
            .card.show .glow {
              animation: glowPulse 3s ease-in-out infinite;
            }
            .card.exit .glow {
              animation: glowOut 0.5s 0s ease-in forwards;
            }
            @keyframes glowPulse {
              0%, 100% { opacity: 0.4; transform: scale(1); }
              50%      { opacity: 0.7; transform: scale(1.08); }
            }
            @keyframes glowOut {
              0%   { opacity: 0.5; transform: scale(1); }
              100% { opacity: 0; transform: scale(1.4); }
            }

            /* ── FanTip label — clean gradient shimmer ── */
            .fantip-label {
              text-align: center;
              font-family: 'Bebas Neue', sans-serif;
              font-size: 30px;
              letter-spacing: 6px;
              margin-bottom: 0;
              opacity: 0;
              transform: translateY(20px) scale(0.8);
              background: linear-gradient(135deg, #ffd580, #ff8fc8, #80cfff, #7bffb0, #ffd580);
              background-size: 400px 400px;
              -webkit-background-clip: text;
              -webkit-text-fill-color: transparent;
              background-clip: text;
              filter: drop-shadow(0 0 8px rgba(255,200,100,0.4));
            }
            .card.show .fantip-label {
              animation: labelIn 0.6s 0s cubic-bezier(0.22,1,0.36,1) forwards,
                         shimmer 2.5s 0.6s linear infinite;
            }
            .card.exit .fantip-label {
              opacity: 1;
              transform: translateY(0) scale(1);
              animation: labelOut 0.35s 0.3s ease-in forwards;
            }
            @keyframes labelIn {
              from { opacity: 0; transform: translateY(20px) scale(0.8); }
              to   { opacity: 1; transform: translateY(0) scale(1); }
            }
            @keyframes labelOut {
              from { opacity: 1; transform: translateY(0) scale(1); }
              to   { opacity: 0; transform: translateY(-15px) scale(0.85); }
            }
            @keyframes shimmer {
              0%   { background-position: 0 0; }
              100% { background-position: 400px 400px; }
            }

            /* ── Divider ── */
            .divider {
              height: 2px;
              margin: 6px auto 8px;
              border-radius: 2px;
              background: linear-gradient(90deg, transparent, rgba(255,255,255,0.7), transparent);
              box-shadow: 0 0 10px rgba(255,200,100,0.3);
              width: 0;
              opacity: 0;
            }
            .card.show .divider {
              animation: lineExpand 0.5s 0.5s cubic-bezier(0.22,1,0.36,1) forwards;
            }
            .card.exit .divider {
              width: 100%;
              opacity: 1;
              animation: lineShrink 0.3s 0.2s ease-in forwards;
            }
            @keyframes lineExpand {
              from { width: 0; opacity: 0; }
              to   { width: 100%; opacity: 1; }
            }
            @keyframes lineShrink {
              from { width: 100%; opacity: 1; }
              to   { width: 0; opacity: 0; }
            }

            /* ── Amount row ── */
            .amount-row {
              text-align: center;
              font-size: 21px;
              font-weight: 700;
              color: #fff;
              margin-bottom: 8px;
              opacity: 0;
              transform: translateY(12px);
            }
            .card.show .amount-row {
              animation: slideUp 0.5s 0.9s cubic-bezier(0.22,1,0.36,1) forwards;
            }
            .card.exit .amount-row {
              opacity: 1;
              transform: translateY(0);
              animation: amountOut 0.3s 0.1s ease-in forwards;
            }
            .amount-row .name {
              font-weight: 800;
              font-size: 22px;
              color: #ffd580;
              text-shadow:
                0 0 10px rgba(255,213,128,0.5),
                0 1px 2px rgba(0,0,0,1),
                0 2px 8px rgba(0,0,0,0.9);
            }
            .amount-row .sent-text {
              color: rgba(255,255,255,0.9);
              font-weight: 700;
              font-size: 17px;
              text-shadow:
                0 1px 2px rgba(0,0,0,1),
                0 2px 8px rgba(0,0,0,0.9);
            }
            .amount-row .rupee {
              font-size: 26px;
              font-weight: 800;
              color: #7bffb0;
              display: inline-block;
              opacity: 0;
              transform: scale(0.5);
              text-shadow:
                0 0 12px rgba(123,255,176,0.6),
                0 0 24px rgba(123,255,176,0.3),
                0 1px 2px rgba(0,0,0,1),
                0 2px 8px rgba(0,0,0,0.9);
            }
            .card.show .amount-row .rupee {
              animation: amountPop 0.4s 1.3s cubic-bezier(0.22,1,0.36,1) forwards,
                         amountGlow 2s 1.7s ease-in-out infinite;
            }
            .card.exit .amount-row .rupee {
              opacity: 1;
              transform: scale(1);
              animation: none;
            }
            @keyframes amountPop {
              0%   { opacity: 0; transform: scale(0.5); }
              60%  { opacity: 1; transform: scale(1.15); }
              100% { opacity: 1; transform: scale(1); }
            }
            @keyframes amountGlow {
              0%, 100% { text-shadow: 0 0 12px rgba(123,255,176,0.4), 0 0 24px rgba(123,255,176,0.2), 0 1px 2px rgba(0,0,0,1), 0 2px 8px rgba(0,0,0,0.9); }
              50%      { text-shadow: 0 0 24px rgba(123,255,176,0.7), 0 0 48px rgba(123,255,176,0.3), 0 1px 2px rgba(0,0,0,1), 0 2px 8px rgba(0,0,0,0.9); }
            }
            @keyframes slideUp {
              from { opacity: 0; transform: translateY(12px); }
              to   { opacity: 1; transform: translateY(0); }
            }
            @keyframes amountOut {
              from { opacity: 1; transform: translateY(0) scale(1); }
              to   { opacity: 0; transform: translateY(-10px) scale(0.9); }
            }

            /* ── Message bubble ── */
            .message-bubble {
              background: transparent;
              border: none;
              border-radius: 16px;
              padding: 10px 16px;
              font-size: 14px;
              font-weight: 700;
              color: rgba(255,255,255,0.95);
              line-height: 1.45;
              text-align: center;
              opacity: 0;
              transform: translateY(10px) scale(0.96);
              max-height: 80px;
              overflow: hidden;
              word-wrap: break-word;
              overflow-wrap: break-word;
              text-shadow:
                0 1px 2px rgba(0,0,0,1),
                0 2px 8px rgba(0,0,0,0.9);
            }
            .card.show .message-bubble {
              animation: msgIn 0.5s 1.5s cubic-bezier(0.22,1,0.36,1) forwards;
            }
            .card.exit .message-bubble {
              opacity: 1;
              transform: translateY(0) scale(1);
              animation: msgOut 0.25s 0s ease-in forwards;
            }
            @keyframes msgIn {
              from { opacity: 0; transform: translateY(10px) scale(0.96); }
              to   { opacity: 1; transform: translateY(0) scale(1); }
            }
            @keyframes msgOut {
              from { opacity: 1; transform: translateY(0) scale(1); }
              to   { opacity: 0; transform: translateY(10px) scale(0.92); }
            }
            .message-bubble.hidden { display: none; }

            .message-text {
              display: -webkit-box;
              -webkit-line-clamp: 3;
              -webkit-box-orient: vertical;
              overflow: hidden;
              text-overflow: ellipsis;
            }

            /* ── Sparkles ── */
            .sparkle-wrap {
              position: absolute;
              inset: 0;
              pointer-events: none;
              overflow: hidden;
            }
            .sparkle-wrap .sparkle {
              position: absolute;
              width: 4px;
              height: 4px;
              border-radius: 50%;
              background: #fff;
              opacity: 0;
            }
            @keyframes sparkleFloat {
              0%   { opacity: 0; transform: translateY(0) scale(0); }
              20%  { opacity: 1; transform: translateY(-10px) scale(1); }
              100% { opacity: 0; transform: translateY(-50px) scale(0); }
            }

            /* ── Confetti ── */
            .confetti-wrap {
              position: absolute;
              inset: 0;
              pointer-events: none;
              overflow: hidden;
            }
            .confetti-wrap span {
              position: absolute;
              border-radius: 2px;
              opacity: 0;
            }
            @keyframes confettiFall {
              0%   { opacity: 1; transform: translateY(-20px) rotate(0deg) scale(1); }
              50%  { opacity: 1; }
              100% { opacity: 0; transform: translateY(120px) rotate(720deg) scale(0.4); }
            }

            /* ── Ring burst ── */
            .ring-burst {
              position: absolute;
              top: 50%;
              left: 50%;
              width: 0;
              height: 0;
              border-radius: 50%;
              border: 2px solid rgba(255,200,100,0.5);
              transform: translate(-50%, -50%);
              opacity: 0;
              pointer-events: none;
            }
            .card.show .ring-burst {
              animation: ringExpand 0.8s 0.2s ease-out forwards;
            }
            .card.show .ring-burst:nth-child(3) {
              animation: ringExpand 0.8s 0.35s ease-out forwards;
              border-color: rgba(123,255,176,0.4);
            }
            @keyframes ringExpand {
              0%   { width: 0; height: 0; opacity: 0.8; }
              100% { width: 350px; height: 350px; opacity: 0; }
            }

            .card.exit .ring-burst {
              width: 200px;
              height: 200px;
              opacity: 0.6;
              animation: ringImplode 0.4s 0.15s ease-in forwards;
            }
            .card.exit .ring-burst:nth-child(3) {
              width: 200px;
              height: 200px;
              opacity: 0.6;
              animation: ringImplode 0.4s 0.25s ease-in forwards;
              border-color: rgba(255,100,150,0.4);
            }
            @keyframes ringImplode {
              0%   { width: 200px; height: 200px; opacity: 0.6; }
              100% { width: 0; height: 0; opacity: 0; }
            }
          </style>
        </head>
        <body>

          <div class="card" id="card">
            <div class="glow"></div>
            <div class="ring-burst"></div>
            <div class="ring-burst"></div>
            <div class="sparkle-wrap" id="sparkles"></div>
            <div class="confetti-wrap" id="confetti"></div>
            <div class="fantip-label">FANTIP</div>
            <div class="divider"></div>
            <div class="amount-row" id="amountRow">
              <span class="name" id="alertName"></span>
              <span class="sent-text"> sent </span>
              <span class="rupee" id="alertAmount"></span>
            </div>
            <div class="message-bubble hidden" id="alertMessage">
              <span class="message-text" id="alertMessageText"></span>
            </div>
          </div>

          <script>
            var STREAM_KEY = '{{STREAM_KEY}}';
            var WS_URL     = 'wss://api.fantips.live/ws/alerts/' + STREAM_KEY + '/donation';
            var SHOW_MS    = 7000;
            var EXIT_MS    = 600;

            var CONFETTI_COLORS = [
              '#ffd580','#7bffb0','#ff8fc8','#80cfff','#ffb347',
              '#c9f','#ff6b6b','#48dbfb','#feca57','#ff9ff3'
            ];

            var card         = document.getElementById('card');
            var nameEl       = document.getElementById('alertName');
            var amountEl     = document.getElementById('alertAmount');
            var messageEl    = document.getElementById('alertMessage');
            var messageText  = document.getElementById('alertMessageText');
            var confettiWrap = document.getElementById('confetti');
            var sparkleWrap  = document.getElementById('sparkles');

            var MAX_MSG_LENGTH = 200;

            var queue   = [];
            var showing = false;
            var ws;

            function connect() {
              ws = new WebSocket(WS_URL);
              ws.onopen = function() {
                console.log('FanTip connected');
              };
              ws.onmessage = function(event) {
                var data = JSON.parse(event.data);
                queue.push(data);
                if (!showing) showNext();
              };
              ws.onclose = function() {
                console.log('FanTip reconnecting...');
                setTimeout(connect, 3000);
              };
              ws.onerror = function() { ws.close(); };
            }

            function burstConfetti() {
              confettiWrap.innerHTML = '';
              for (var i = 0; i < 40; i++) {
                var el = document.createElement('span');
                var ci = i % CONFETTI_COLORS.length;
                var w  = 5 + Math.random() * 8;
                var h  = 5 + Math.random() * 8;
                el.style.background   = CONFETTI_COLORS[ci];
                el.style.left         = (5 + Math.random() * 90) + '%';
                el.style.top          = (Math.random() * 20) + '%';
                el.style.width        = w + 'px';
                el.style.height       = h + 'px';
                el.style.borderRadius = Math.random() > 0.5 ? '50%' : '2px';
                el.style.animation    = 'confettiFall ' + (1.0 + Math.random() * 1.0) + 's ' + (0.1 + Math.random() * 0.8) + 's ease forwards';
                confettiWrap.appendChild(el);
              }
            }

            function burstSparkles() {
              sparkleWrap.innerHTML = '';
              for (var i = 0; i < 20; i++) {
                var el = document.createElement('div');
                el.className    = 'sparkle';
                el.style.left   = (10 + Math.random() * 80) + '%';
                el.style.top    = (30 + Math.random() * 50) + '%';
                var size = (2 + Math.random() * 4) + 'px';
                el.style.width      = size;
                el.style.height     = size;
                el.style.background = CONFETTI_COLORS[i % CONFETTI_COLORS.length];
                el.style.boxShadow  = '0 0 6px ' + CONFETTI_COLORS[i % CONFETTI_COLORS.length];
                el.style.animation  = 'sparkleFloat ' + (0.8 + Math.random() * 1.2) + 's ' + (0.5 + Math.random() * 2.0) + 's ease forwards';
                sparkleWrap.appendChild(el);
              }
            }

            function truncateMessage(msg) {
              if (!msg) return '';
              msg = msg.trim();
              if (msg.length > MAX_MSG_LENGTH) {
                return msg.substring(0, MAX_MSG_LENGTH) + '...';
              }
              return msg;
            }

            function showNext() {
              if (queue.length === 0) { showing = false; return; }
              showing  = true;
              var data = queue.shift();

              nameEl.textContent   = data.donorName || 'Someone';
              amountEl.textContent = '\\u20b9' + Math.round(data.amount || 0).toLocaleString('en-IN');

              var msg = truncateMessage(data.donorMessage || '');
              if (msg && msg.length > 0) {
                messageText.textContent = msg;
                messageEl.classList.remove('hidden');
              } else {
                messageText.textContent = '';
                messageEl.classList.add('hidden');
              }

              card.classList.remove('show', 'exit');
              void card.offsetWidth;

              card.classList.add('show');
              burstConfetti();
              burstSparkles();

              setTimeout(function() {
                card.classList.remove('show');
                void card.offsetWidth;
                card.classList.add('exit');

                setTimeout(function() {
                  card.classList.remove('exit');
                  confettiWrap.innerHTML = '';
                  sparkleWrap.innerHTML  = '';
                  showNext();
                }, EXIT_MS);
              }, SHOW_MS);
            }

            connect();
          </script>
        </body>
        </html>
        """;

        return html.replace("{{STREAM_KEY}}", streamKey);
    }
}
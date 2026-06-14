package com.funtip.obs.templates;

public class TopDonorWidgetTemplate {

    public static String build(String streamKey) {

        String html = """
        <!DOCTYPE html>
        <html>
        <head>
          <meta charset="UTF-8"/>
          <link href="https://fonts.googleapis.com/css2?family=Bebas+Neue&family=Nunito:wght@400;600;700;800&display=swap" rel="stylesheet"/>
          <style>
            * { margin: 0; padding: 0; box-sizing: border-box; }

            body {
              background: transparent;
              width:      100vw;
              height:     100vh;
              display:    flex;
              align-items: flex-start;
              padding:    16px;
              overflow:   hidden;
            }

            .widget {
              display:       inline-flex;
              align-items:   center;
              height:        28px;
              background:    rgba(0,0,0,0.75);
              border-radius: 6px;
              overflow:      hidden;
            }

            .widget-brand {
              flex-shrink:  0;
              padding:      0 12px;
              height:       100%;
              display:      flex;
              align-items:  center;
              gap:          5px;
              background:   rgba(255,255,255,0.08);
              border-right: 1px solid rgba(255,255,255,0.1);
            }

            .widget-brand .icon  { font-size: 11px; }

            .widget-brand .label {
              font-family:    'Bebas Neue', sans-serif;
              font-size:      12px;
              letter-spacing: 2px;
              background:     linear-gradient(135deg, #ffd580, #ff8fc8, #80cfff, #7bffb0, #ffd580);
              background-size: 400px 400px;
              -webkit-background-clip: text;
              -webkit-text-fill-color: transparent;
              background-clip: text;
              animation:      shimmer 2.5s linear infinite;
            }
            @keyframes shimmer {
              0%   { background-position: 0 0; }
              100% { background-position: 400px 400px; }
            }

            .widget-display {
              display:     none;
              align-items: center;
              padding:     0 14px;
              gap:         6px;
              height:      100%;
            }

            .donor-name {
              font-family: 'Nunito', sans-serif;
              font-size:   12px;
              font-weight: 700;
              color:       #ffd580;
              text-shadow: 0 0 6px rgba(255,213,128,0.3);
              white-space: nowrap;
              opacity:     0;
            }
            .donor-name.show {
              animation: fadeIn 0.4s cubic-bezier(0.22,1,0.36,1) forwards;
            }

            .donor-amount {
              font-family: 'Nunito', sans-serif;
              font-size:   12px;
              font-weight: 800;
              color:       #7bffb0;
              text-shadow: 0 0 6px rgba(123,255,176,0.3);
              white-space: nowrap;
              opacity:     0;
            }
            .donor-amount.show {
              animation: fadeIn 0.4s 0.1s cubic-bezier(0.22,1,0.36,1) forwards;
            }

            @keyframes fadeIn {
              from { opacity: 0; transform: translateY(4px); }
              to   { opacity: 1; transform: translateY(0); }
            }
            @keyframes fadeOut {
              from { opacity: 1; transform: translateY(0); }
              to   { opacity: 0; transform: translateY(-4px); }
            }

            .waiting {
              display:     flex;
              align-items: center;
              height:      100%;
              padding:     0 14px;
              gap:         6px;
            }
            .waiting span {
              font-family: 'Nunito', sans-serif;
              font-size:   11px;
              font-weight: 600;
              color:       rgba(255,255,255,0.35);
            }
            .dot-pulse { display: inline-flex; gap: 3px; }
            .dot-pulse span {
              width: 3px; height: 3px; border-radius: 50%;
              background: rgba(255,255,255,0.3);
              animation: pulse 1.4s ease-in-out infinite;
            }
            .dot-pulse span:nth-child(2) { animation-delay: 0.2s; }
            .dot-pulse span:nth-child(3) { animation-delay: 0.4s; }
            @keyframes pulse {
              0%, 80%, 100% { opacity: 0.3; transform: scale(0.8); }
              40%           { opacity: 1;   transform: scale(1.1); }
            }
          </style>
        </head>
        <body>

          <div class="widget" id="widget">
            <div class="widget-brand">
              <span class="icon">🏆</span>
              <span class="label">TOP DONOR</span>
            </div>
            <div class="waiting" id="waiting">
              <span>Waiting for donors</span>
              <div class="dot-pulse">
                <span></span><span></span><span></span>
              </div>
            </div>
            <div class="widget-display" id="display">
              <span class="donor-name"   id="donorName"></span>
              <span class="donor-amount" id="donorAmount"></span>
            </div>
          </div>

          <script>
            var STREAM_KEY  = '{{STREAM_KEY}}';
            var WS_URL      = 'wss://api.fantips.live/ws/alerts/' + STREAM_KEY + '/top-donor';

            var display     = document.getElementById('display');
            var waiting     = document.getElementById('waiting');
            var donorName   = document.getElementById('donorName');
            var donorAmount = document.getElementById('donorAmount');
            var ws;

            function connect() {
              ws = new WebSocket(WS_URL);
              ws.onopen  = function() { console.log('Top donor connected'); };
              ws.onmessage = function(event) {
                var data = JSON.parse(event.data);
                updateWidget(data);
              };
              ws.onclose = function() { setTimeout(connect, 3000); };
              ws.onerror = function() { ws.close(); };
            }

            function updateWidget(data) {
              var name = data.name || '';
              var amt  = data.amount || 0;

              // ── RESET: empty name or zero amount → show waiting state ──
              if (!name || amt === 0) {
                display.style.display  = 'none';
                waiting.style.display  = 'flex';
                donorName.textContent  = '';
                donorAmount.textContent = '';
                donorName.classList.remove('show');
                donorAmount.classList.remove('show');
                return;
              }

              waiting.style.display = 'none';
              display.style.display = 'flex';

              donorName.classList.remove('show');
              donorAmount.classList.remove('show');
              donorName.style.animation   = 'fadeOut 0.25s ease-in forwards';
              donorAmount.style.animation = 'fadeOut 0.25s ease-in forwards';

              setTimeout(function() {
                donorName.textContent   = name;
                donorAmount.textContent = '\\u20b9' + Math.round(amt).toLocaleString('en-IN');

                donorName.style.animation   = '';
                donorAmount.style.animation = '';
                void donorName.offsetWidth;

                donorName.classList.add('show');
                donorAmount.classList.add('show');
              }, 280);
            }

            connect();
          </script>
        </body>
        </html>
        """;

        return html.replace("{{STREAM_KEY}}", streamKey);
    }
}
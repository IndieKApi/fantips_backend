package com.funtip.obs.templates;

public class DonorTickerTemplate {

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
              align-items: flex-end;
              padding:    16px;
              overflow:   hidden;
            }

            .ticker {
              display:       flex;
              align-items:   center;
              height:        36px;
              background:    rgba(0,0,0,0.75);
              border-radius: 8px;
              overflow:      hidden;
            }

            .ticker-brand {
              flex-shrink:  0;
              padding:      0 14px;
              height:       100%;
              display:      flex;
              align-items:  center;
              background:   rgba(255,255,255,0.08);
              border-right: 1px solid rgba(255,255,255,0.1);
            }
            .ticker-brand span {
              font-family:    'Bebas Neue', sans-serif;
              font-size:      14px;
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

            .ticker-display {
              padding:     0 16px;
              height:      100%;
              display:     flex;
              align-items: center;
              gap:         6px;
            }

            .ticker-entry {
              display:     flex;
              align-items: center;
              gap:         6px;
              opacity:     0;
            }
            .ticker-entry.show { animation: fadeIn  0.4s cubic-bezier(0.22,1,0.36,1) forwards; }
            .ticker-entry.hide { animation: fadeOut 0.3s ease-in forwards; }

            @keyframes fadeIn {
              from { opacity: 0; transform: translateY(6px); }
              to   { opacity: 1; transform: translateY(0); }
            }
            @keyframes fadeOut {
              from { opacity: 1; transform: translateY(0); }
              to   { opacity: 0; transform: translateY(-6px); }
            }

            .ticker-name {
              font-family: 'Nunito', sans-serif;
              font-size:   12px; font-weight: 700;
              color:       rgba(255,255,255,0.85);
              white-space: nowrap;
            }
            .ticker-amount {
              font-family: 'Nunito', sans-serif;
              font-size:   12px; font-weight: 800;
              color:       #7bffb0;
              text-shadow: 0 0 6px rgba(123,255,176,0.3);
              white-space: nowrap;
            }

            .ticker-waiting {
              display:     flex;
              align-items: center;
              height:      100%;
              padding:     0 16px;
              gap:         6px;
            }
            .ticker-waiting span {
              font-family: 'Nunito', sans-serif;
              font-size:   12px; font-weight: 600;
              color:       rgba(255,255,255,0.35);
            }
            .dot-pulse { display: inline-flex; gap: 3px; }
            .dot-pulse span {
              width: 4px; height: 4px; border-radius: 50%;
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

          <div class="ticker">
            <div class="ticker-brand"><span>FANTIP</span></div>
            <div class="ticker-waiting" id="waiting">
              <span>Waiting for donors</span>
              <div class="dot-pulse">
                <span></span><span></span><span></span>
              </div>
            </div>
            <div class="ticker-display" id="display" style="display:none;">
              <div class="ticker-entry" id="entry">
                <span class="ticker-name"   id="dName"></span>
                <span class="ticker-amount" id="dAmount"></span>
              </div>
            </div>
          </div>

          <script>
            var STREAM_KEY = '{{STREAM_KEY}}';
            var WS_URL     = 'wss://api.fantips.live/ws/alerts/' + STREAM_KEY + '/ticker';
            var CYCLE_MS   = 3000;

            var display = document.getElementById('display');
            var waiting = document.getElementById('waiting');
            var entry   = document.getElementById('entry');
            var dName   = document.getElementById('dName');
            var dAmount = document.getElementById('dAmount');

            var donors  = [];
            var index   = 0;
            var cycling = false;
            var ws;

            function connect() {
              ws = new WebSocket(WS_URL);
              ws.onopen    = function() { console.log('Ticker connected'); };
              ws.onmessage = function(event) {
                var data      = JSON.parse(event.data);
                var newDonors = data.donors || [];

                // ── RESET: empty donors → stop cycling, show waiting ──
                if (newDonors.length === 0) {
                  donors  = [];
                  index   = 0;
                  cycling = false;
                  entry.classList.remove('show', 'hide');
                  dName.textContent   = '';
                  dAmount.textContent = '';
                  display.style.display = 'none';
                  waiting.style.display = 'flex';
                  return;
                }

                donors = newDonors;
                waiting.style.display = 'none';
                display.style.display = 'flex';

                if (!cycling) {
                  cycling = true;
                  index   = 0;
                  showNext();
                }
              };
              ws.onclose = function() { setTimeout(connect, 3000); };
              ws.onerror = function() { ws.close(); };
            }

            function showNext() {
              // Stop if reset cleared donors mid-cycle
              if (donors.length === 0) {
                cycling = false;
                return;
              }

              if (index >= donors.length) index = 0;
              var donor = donors[index];
              index++;

              entry.classList.remove('show');
              entry.classList.add('hide');

              setTimeout(function() {
                dName.textContent   = donor.name;
                dAmount.textContent = '\\u20b9' + Math.round(donor.amount).toLocaleString('en-IN');

                entry.classList.remove('hide');
                void entry.offsetWidth;
                entry.classList.add('show');
              }, 350);

              setTimeout(showNext, CYCLE_MS);
            }

            connect();
          </script>
        </body>
        </html>
        """;

        return html.replace("{{STREAM_KEY}}", streamKey);
    }
}
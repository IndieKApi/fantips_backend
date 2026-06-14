package com.funtip.obs.templates;

public class Top3WidgetTemplate {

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
              justify-content: flex-start;
              padding:    16px;
              overflow:   hidden;
            }

            .widget {
              width:         320px;
              background:    rgba(0,0,0,0.75);
              border-radius: 10px;
              padding:       12px 16px 8px;
              overflow:      hidden;
            }

            .widget-header {
              display:         flex;
              align-items:     center;
              justify-content: space-between;
              margin-bottom:   10px;
            }

            .widget-label {
              font-family:    'Bebas Neue', sans-serif;
              font-size:      13px;
              letter-spacing: 2px;
              text-transform: uppercase;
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

            .widget-icon { font-size: 14px; }

            .donor-row {
              display:       flex;
              align-items:   center;
              gap:           10px;
              padding:       6px 0;
              border-bottom: 1px solid rgba(255,255,255,0.06);
              opacity:       0;
              animation:     rowIn 0.4s ease forwards;
            }
            .donor-row:last-child { border-bottom: none; }
            .donor-row:nth-child(1) { animation-delay: 0s; }
            .donor-row:nth-child(2) { animation-delay: 0.1s; }
            .donor-row:nth-child(3) { animation-delay: 0.2s; }

            @keyframes rowIn {
              from { opacity: 0; transform: translateX(-8px); }
              to   { opacity: 1; transform: translateX(0); }
            }

            .donor-rank {
              width: 22px; height: 22px; border-radius: 6px;
              display: flex; align-items: center; justify-content: center;
              font-family: 'Nunito', sans-serif;
              font-size: 11px; font-weight: 800; flex-shrink: 0;
            }
            .rank-1 { background: rgba(255,213,128,0.2); color: #ffd580; box-shadow: 0 0 8px rgba(255,213,128,0.3); }
            .rank-2 { background: rgba(192,192,192,0.15); color: rgba(255,255,255,0.6); }
            .rank-3 { background: rgba(205,127,50,0.15); color: rgba(205,160,100,0.8); }

            .donor-name {
              flex: 1;
              font-family: 'Nunito', sans-serif;
              font-size: 12px; font-weight: 700;
              color: rgba(255,255,255,0.85);
              white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
            }
            .donor-row:first-child .donor-name {
              color: #ffd580;
              text-shadow: 0 0 6px rgba(255,213,128,0.3);
            }

            .donor-amount {
              font-family: 'Nunito', sans-serif;
              font-size: 12px; font-weight: 800;
              color: #7bffb0; flex-shrink: 0;
              text-shadow: 0 0 6px rgba(123,255,176,0.3);
            }

            .waiting {
              display: flex; align-items: center; gap: 6px; padding: 6px 0;
            }
            .waiting span {
              font-family: 'Nunito', sans-serif;
              font-size: 11px; font-weight: 600;
              color: rgba(255,255,255,0.35);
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
          <div class="widget">
            <div class="widget-header">
              <span class="widget-label">Top Donors</span>
              <span class="widget-icon">🏅</span>
            </div>
            <div id="donorList">
              <div class="waiting" id="waiting">
                <span>Waiting for donors</span>
                <div class="dot-pulse">
                  <span></span><span></span><span></span>
                </div>
              </div>
            </div>
          </div>

          <script>
            var STREAM_KEY = '{{STREAM_KEY}}';
            var WS_URL     = 'wss://api.fantips.live/ws/alerts/' + STREAM_KEY + '/top3';

            var list = document.getElementById('donorList');
            var ws;

            function connect() {
              ws = new WebSocket(WS_URL);
              ws.onopen    = function() { console.log('Top3 connected'); };
              ws.onmessage = function(event) {
                var data = JSON.parse(event.data);
                updateWidget(data);
              };
              ws.onclose = function() { setTimeout(connect, 3000); };
              ws.onerror = function() { ws.close(); };
            }

            function updateWidget(data) {
              var donors    = data.donors || [];
              var rankClass = ['rank-1', 'rank-2', 'rank-3'];
              var medals    = ['1', '2', '3'];

              // ── RESET: empty donors → show waiting state ──
              if (donors.length === 0) {
                list.innerHTML = '<div class="waiting" id="waiting">'
                  + '<span>Waiting for donors</span>'
                  + '<div class="dot-pulse"><span></span><span></span><span></span></div>'
                  + '</div>';
                return;
              }

              var html = '';
              for (var i = 0; i < donors.length; i++) {
                var d   = donors[i];
                var amt = '\\u20b9' + Math.round(d.amount).toLocaleString('en-IN');
                html += '<div class="donor-row">';
                html += '<div class="donor-rank ' + rankClass[i] + '">' + medals[i] + '</div>';
                html += '<div class="donor-name">' + escapeHtml(d.name) + '</div>';
                html += '<div class="donor-amount">' + amt + '</div>';
                html += '</div>';
              }
              list.innerHTML = html;
            }

            function escapeHtml(text) {
              var div = document.createElement('div');
              div.textContent = text;
              return div.innerHTML;
            }

            connect();
          </script>
        </body>
        </html>
        """;

        return html.replace("{{STREAM_KEY}}", streamKey);
    }
}
package com.funtip.obs.templates;

public class GoalWidgetTemplate {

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

            /* ── Widget container ── */
            .widget {
              width:         320px;
              background:    rgba(0,0,0,0.75);
              border-radius: 10px;
              padding:       12px 16px 10px;
              overflow:      hidden;
            }

            /* ── Header row ── */
            .widget-header {
              display:       flex;
              align-items:   center;
              justify-content: space-between;
              margin-bottom: 8px;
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

            .widget-icon {
              font-size: 14px;
            }

            /* ── Amounts row ── */
            .goal-amounts {
              display:        flex;
              align-items:    baseline;
              gap:            6px;
              margin-bottom:  8px;
            }

            .goal-current {
              font-family: 'Nunito', sans-serif;
              font-size:   20px;
              font-weight: 800;
              color:       #7bffb0;
              text-shadow: 0 0 8px rgba(123,255,176,0.4);
              transition:  all 0.4s ease;
            }

            .goal-target {
              font-family: 'Nunito', sans-serif;
              font-size:   12px;
              font-weight: 600;
              color:       rgba(255,255,255,0.35);
            }

            .goal-percentage {
              font-family:  'Nunito', sans-serif;
              font-size:    11px;
              font-weight:  700;
              color:        rgba(255,255,255,0.5);
              margin-left:  auto;
              transition:   all 0.4s ease;
            }

            /* ── Progress bar ── */
            .goal-bar-wrap {
              width:         100%;
              height:        6px;
              background:    rgba(255,255,255,0.08);
              border-radius: 3px;
              overflow:      hidden;
            }

            .goal-bar-fill {
              height:        100%;
              width:         0%;
              border-radius: 3px;
              background:    linear-gradient(90deg, #7bffb0, #80cfff);
              box-shadow:    0 0 8px rgba(123,255,176,0.4);
              transition:    width 0.8s cubic-bezier(0.22,1,0.36,1);
              position:      relative;
            }

            /* Shine sweep on the bar */
            .goal-bar-fill::after {
              content:    '';
              position:   absolute;
              top:        0;
              left:       -100%;
              width:      100%;
              height:     100%;
              background: linear-gradient(90deg, transparent, rgba(255,255,255,0.3), transparent);
              animation:  barShine 3s ease-in-out infinite;
            }
            @keyframes barShine {
              0%   { left: -100%; }
              50%  { left: 100%; }
              100% { left: 100%; }
            }

            /* ── Goal reached celebration ── */
            .widget.reached {
              animation: reachedPulse 0.6s ease-in-out 3;
            }
            .widget.reached .goal-current {
              color:       #ffd580;
              text-shadow: 0 0 12px rgba(255,213,128,0.6), 0 0 24px rgba(255,213,128,0.3);
            }
            .widget.reached .goal-bar-fill {
              background: linear-gradient(90deg, #ffd580, #ff8fc8, #7bffb0);
              box-shadow: 0 0 12px rgba(255,213,128,0.5);
            }
            .widget.reached .goal-percentage {
              color: #ffd580;
            }
            @keyframes reachedPulse {
              0%, 100% { transform: scale(1); }
              50%      { transform: scale(1.02); }
            }

            /* ── Confetti for goal reached ── */
            .confetti-wrap {
              position:       absolute;
              top:            0;
              left:           0;
              right:          0;
              bottom:         0;
              pointer-events: none;
              overflow:       hidden;
            }
            .confetti-wrap span {
              position:      absolute;
              border-radius: 2px;
              opacity:       0;
            }
            @keyframes confettiBurst {
              0%   { opacity: 1; transform: translateY(0) rotate(0deg) scale(1); }
              100% { opacity: 0; transform: translateY(60px) rotate(360deg) scale(0.3); }
            }
          </style>
        </head>
        <body>

          <div class="widget" id="widget" style="position:relative;">
            <div class="confetti-wrap" id="confetti"></div>
            <div class="widget-header">
              <span class="widget-label">Stream Goal</span>
              <span class="widget-icon"></span>
            </div>
            <div class="goal-amounts">
              <span class="goal-current" id="goalCurrent">₹0</span>
              <span class="goal-target" id="goalTarget">/ ₹10,000</span>
              <span class="goal-percentage" id="goalPercentage">0%</span>
            </div>
            <div class="goal-bar-wrap">
              <div class="goal-bar-fill" id="goalBarFill"></div>
            </div>
          </div>

          <script>
            var STREAM_KEY = '{{STREAM_KEY}}';
            var WS_URL     = 'wss://api.fantips.live/ws/alerts/' + STREAM_KEY + '/goal';

            var CONFETTI_COLORS = [
              '#ffd580','#7bffb0','#ff8fc8','#80cfff','#ffb347','#c9f'
            ];

            var widget     = document.getElementById('widget');
            var current    = document.getElementById('goalCurrent');
            var target     = document.getElementById('goalTarget');
            var barFill    = document.getElementById('goalBarFill');
            var percentage = document.getElementById('goalPercentage');
            var confetti   = document.getElementById('confetti');

            var ws;

            function connect() {
              ws = new WebSocket(WS_URL);

              ws.onopen = function() {
                console.log('Goal widget connected');
              };

              ws.onmessage = function(event) {
                var data = JSON.parse(event.data);

                current.textContent    = '\\u20b9' + Math.round(data.currentTotal).toLocaleString('en-IN');
                target.textContent     = '/ \\u20b9' + Math.round(data.goalAmount).toLocaleString('en-IN');
                barFill.style.width    = Math.min(data.percentage, 100) + '%';
                percentage.textContent = Math.min(data.percentage, 100) + '%';

                if (data.justReached) {
                  widget.classList.add('reached');
                  burstConfetti();
                  setTimeout(function() {
                    widget.classList.remove('reached');
                    confetti.innerHTML = '';
                  }, 4000);
                }
              };

              ws.onclose = function() {
                setTimeout(connect, 3000);
              };
              ws.onerror = function() { ws.close(); };
            }

            function burstConfetti() {
              confetti.innerHTML = '';
              for (var i = 0; i < 24; i++) {
                var el = document.createElement('span');
                var ci = i % CONFETTI_COLORS.length;
                var w  = 4 + Math.random() * 6;
                var h  = 4 + Math.random() * 6;
                el.style.background   = CONFETTI_COLORS[ci];
                el.style.left         = (5 + Math.random() * 90) + '%';
                el.style.top          = (Math.random() * 20) + '%';
                el.style.width        = w + 'px';
                el.style.height       = h + 'px';
                el.style.borderRadius = Math.random() > 0.5 ? '50%' : '2px';
                el.style.animation    = 'confettiBurst ' + (0.8 + Math.random() * 0.8) + 's ' + (Math.random() * 0.5) + 's ease forwards';
                confetti.appendChild(el);
              }
            }

            connect();
          </script>
        </body>
        </html>
        """;

        return html.replace("{{STREAM_KEY}}", streamKey);
    }
}
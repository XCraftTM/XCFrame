package dev.xcrafttm.xcframe.paper.web;

import dev.xcrafttm.xcframe.paper.text.Messages;

/** The upload page: one plain HTML form with drag and drop, texts from the messages file. */
final class UploadPage {

    private UploadPage() {
    }

    private static String html(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String page(String title, String body) {
        return """
                <!doctype html>
                <html lang="en">
                <head>
                <meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <title>%s</title>
                <link rel="icon" type="image/png" href="/favicon.png">
                <style>
                  :root { color-scheme: dark; }
                  body { margin: 0; min-height: 100vh; display: flex; align-items: center; justify-content: center;
                         background: #0e1a22; color: #e8f6f7; font: 16px/1.5 system-ui, sans-serif; }
                  main { width: min(480px, calc(100vw - 32px)); }
                  h1 { margin: 0 0 4px; font-size: 24px; display: flex; align-items: center; gap: 10px; }
                  h1 img { width: 36px; height: 36px; }
                  p { margin: 0 0 16px; color: #b8e9ee; }
                  label.drop { display: block; border: 2px dashed #2ee6d6; border-radius: 14px; padding: 36px 16px;
                               text-align: center; cursor: pointer; background: #12303a; }
                  label.drop.over { background: #174452; }
                  input[type=file] { display: none; }
                  #status { margin-top: 16px; min-height: 1.5em; font-weight: 600; }
                  .ok { color: #7dffb0; } .err { color: #ff8f8f; }
                  progress { width: 100%%; margin-top: 12px; accent-color: #2ee6d6; }
                </style>
                </head>
                <body><main>%s</main></body>
                </html>
                """.formatted(html(title), body);
    }

    static String form(Messages m, long maxBytes) {
        String title = m.plain("web.title");
        String body = """
                <h1><img src="/favicon.png" alt="">%s</h1>
                <p>%s</p>
                <label class="drop" id="drop">%s<input type="file" id="file" accept="image/*"></label>
                <progress id="bar" value="0" max="1" hidden></progress>
                <div id="status"></div>
                <script>
                const max = %d, drop = document.getElementById('drop'), input = document.getElementById('file');
                const status = document.getElementById('status'), bar = document.getElementById('bar');
                const msg = { big: %s, sending: %s, error: %s };
                function show(text, ok) { status.textContent = text; status.className = ok ? 'ok' : 'err'; }
                function send(file) {
                  if (!file) return;
                  if (file.size > max) { show(msg.big, false); return; }
                  const xhr = new XMLHttpRequest();
                  xhr.open('POST', location.pathname);
                  xhr.setRequestHeader('X-File-Name', encodeURIComponent(file.name));
                  bar.hidden = false; show(msg.sending, true);
                  xhr.upload.onprogress = e => { if (e.lengthComputable) bar.value = e.loaded / e.total; };
                  xhr.onload = () => {
                    bar.hidden = true;
                    try { const r = JSON.parse(xhr.responseText); show(r.message, r.ok); }
                    catch (e) { show(msg.error, false); }
                    input.disabled = true;
                  };
                  xhr.onerror = () => { bar.hidden = true; show(msg.error, false); };
                  xhr.send(file);
                }
                input.onchange = () => send(input.files[0]);
                ['dragenter', 'dragover'].forEach(t => drop.addEventListener(t, e => { e.preventDefault(); drop.classList.add('over'); }));
                ['dragleave', 'drop'].forEach(t => drop.addEventListener(t, e => { e.preventDefault(); drop.classList.remove('over'); }));
                drop.addEventListener('drop', e => { e.preventDefault(); send(e.dataTransfer.files[0]); });
                </script>
                """.formatted(html(title), html(m.plain("web.intro")), html(m.plain("web.drop")), maxBytes,
                js(m.plain("upload.too-big", Messages.arg("max", maxBytes / 1024 / 1024))),
                js(m.plain("web.sending")), js(m.plain("web.error")));
        return page(title, body);
    }

    static String expired(Messages m) {
        String body = """
                <h1><img src="/favicon.png" alt="">%s</h1>
                <p>%s</p>
                """.formatted(html(m.plain("web.expired-title")), html(m.plain("web.expired")));
        return page(m.plain("web.title"), body);
    }

    private static String js(String s) {
        return "\"" + UploadWebServer.escape(s) + "\"";
    }
}

function formatTime(ms) {
  if (!ms) return "--:--";
  const d = new Date(ms);
  return d.toLocaleTimeString("ar-EG", { hour: "2-digit", minute: "2-digit" });
}

function formatElapsed(startMs) {
  const diffSec = Math.max(0, Math.floor((Date.now() - startMs) / 1000));
  const hrs = Math.floor(diffSec / 3600);
  const mins = Math.floor((diffSec % 3600) / 60);
  return hrs > 0 ? `${hrs} ساعة و ${mins} دقيقة` : `${mins} دقيقة`;
}

async function postForm(url, dataObj) {
  const body = new URLSearchParams(dataObj);
  const res = await fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded;charset=UTF-8" },
    body: body.toString()
  });
  return res.json();
}

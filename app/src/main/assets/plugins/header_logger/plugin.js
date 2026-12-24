function onRequest(ctx) {
  brp.log("JS REQ " + ctx.method + " " + ctx.url);
  return { log: "Logged request " + ctx.method };
}

function onResponse(ctx) {
  brp.log("JS RESP " + ctx.statusCode + " " + ctx.url);
  return { log: "Logged status " + ctx.statusCode };
}

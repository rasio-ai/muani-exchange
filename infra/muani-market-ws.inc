if ($request_method != GET) { return 405; }
if ($http_upgrade !~* ^websocket$) { return 426; }
if ($http_origin != https://exchange.example.org) { return 403; }
limit_conn muani_streams 8;
limit_req zone=muani_market burst=15 nodelay;
limit_req_status 429;
access_log off;
proxy_http_version 1.1;
proxy_connect_timeout 2s;
proxy_read_timeout 90s;
proxy_next_upstream off;
proxy_pass_request_headers off;
proxy_pass_request_body off;
proxy_set_header Host $host;
proxy_set_header Upgrade websocket;
proxy_set_header Connection upgrade;
proxy_set_header Origin $http_origin;
proxy_set_header Sec-WebSocket-Key $http_sec_websocket_key;
proxy_set_header Sec-WebSocket-Version $http_sec_websocket_version;
proxy_set_header Sec-WebSocket-Protocol $http_sec_websocket_protocol;
proxy_hide_header Set-Cookie;

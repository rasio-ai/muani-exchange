if ($request_method !~ ^(GET|HEAD)$) { return 405; }
limit_req zone=muani_market burst=30 nodelay;
limit_req_status 429;
access_log off;
proxy_http_version 1.1;
proxy_connect_timeout 2s;
proxy_read_timeout 12s;
proxy_next_upstream off;
proxy_pass_request_headers off;
proxy_pass_request_body off;
proxy_set_header Host $host;
proxy_set_header Connection "";
proxy_set_header Content-Length "";
proxy_hide_header Access-Control-Allow-Origin;
proxy_hide_header Access-Control-Allow-Credentials;
proxy_hide_header Set-Cookie;

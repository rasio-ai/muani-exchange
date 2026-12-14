package com.rasio.shared.interceptor;

import com.rasio.shared.constant.SysConstant;
import org.json.JSONException;
import org.json.JSONObject;
import org.springframework.web.servlet.handler.HandlerInterceptorAdapter;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;

public class MemberInterceptor extends HandlerInterceptorAdapter {
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException, JSONException {
        HttpSession session = request.getSession(false);
        if (session != null && session.getAttribute(SysConstant.SESSION_MEMBER) != null) return true;
        ajaxReturn(response, 4000, "The current login status has expired, please login again!");
        return false;
    }

    public static void ajaxReturn(HttpServletResponse response, int code, String message) throws IOException, JSONException {
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json; charset=UTF-8");
        JSONObject body = new JSONObject();
        body.put("code", code);
        body.put("message", message);
        response.getWriter().write(body.toString());
    }
}

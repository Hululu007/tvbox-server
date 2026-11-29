package com.example.tvboxserver.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** /admin 方便直接打开发布后台（真正的页面在 static/admin/index.html）。 */
@Controller
public class AdminPageController {

    @GetMapping("/admin")
    public String admin() {
        return "redirect:/admin/index.html";
    }
}

package com.documind.controller;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@ConditionalOnProperty(name = "documind.react-ui", havingValue = "true")
class ReactPages {
	@GetMapping("/sample")
	String sample() {
		return "forward:/index.html";
	}
}

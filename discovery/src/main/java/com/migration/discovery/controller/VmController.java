package com.migration.discovery.controller;

import com.migration.discovery.dto.VmDiscoveryDto;
import com.migration.discovery.service.VmService;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/vms")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class VmController {

    private final VmService vmService;

    @GetMapping
    public Flux<VmDiscoveryDto> list() {
        return vmService.listVMs();
    }

    @GetMapping("/{id}")
    public Mono<VmDiscoveryDto> get(@PathVariable String id) {
        return vmService.getVm(id);
    }


}
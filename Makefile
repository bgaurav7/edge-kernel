# EdgeKernel orchestration SDK — run from repo root.
# Native AARs / xcframeworks / models: build in sibling edge-kernel-core (CORE_ROOT).
SHELL := /bin/bash

CORE_ROOT ?= $(abspath $(CURDIR)/../edge-kernel-core)
ANDROID_DIR := platforms/android
IOS_DEMO_PROJECT := platforms/ios/EdgeKernelDemo.xcodeproj
IOS_DEMO_SCHEME := EdgeKernelDemo
IOS_DEMO_DERIVED := build/ios-demo

# Model selection — keep in sync with edge-kernel-core/Makefile
MODEL_ID   ?= gemma-4-e2b
m          ?=
MODELS_ROOT ?= $(CORE_ROOT)/third_party/models

_mf_gemma-4-e2b      := gemma-4-E2B-it.litertlm
_mf_gemma-4-e4b      := gemma-4-E4B-it.litertlm
_mf_gemma-3n-e2b     := gemma-3n-E2B-it.litertlm
_mf_gemma-3n-e4b     := gemma-3n-E4B-it.litertlm
_mf_gemma-3-1b       := Gemma3-1B-IT_multi-prefill-seq_q4_ekv4096.litertlm
_mf_gemma-3-270m     := gemma3-270m-it-q8.litertlm
_mf_functiongemma    := mobile-actions_q8_ekv1024.litertlm
_mf_phi-4-mini       := Phi-4-mini-instruct_multi-prefill-seq_q8_ekv4096.litertlm
_mf_qwen3-0.6b       := Qwen3-0.6B.litertlm
_mf_qwen2.5-1.5b     := Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm
_mf_deepseek-r1-1.5b := DeepSeek-R1-Distill-Qwen-1.5B_multi-prefill-seq_q8_ekv4096.litertlm
_mf_fastvlm-0.5b     := FastVLM-0.5B.litertlm
MODEL_FILES ?= $(_mf_$(MODEL_ID))

_EFF_MODEL_ID    := $(or $(m),$(MODEL_ID))
_EFF_MODEL_FILES := $(_mf_$(_EFF_MODEL_ID))

.PHONY: help test
help:
	@echo "EdgeKernel — run from repo root"
	@echo ""
	@echo "  make dev a            Android demo: build/install/logcat"
	@echo "  make clean a          Gradle clean for Android demo app only"
	@echo "  make dev i            iOS demo: build Simulator/device + logs"
	@echo "  make clean i          Remove iOS demo DerivedData (build/ios-demo)"
	@echo ""
	@echo "  make test             Unit tests: Android + iOS (pass/fail + coverage summary)"
	@echo "  make test a           Android: JUnit + JaCoCo line coverage report"
	@echo "  make test i           iOS: xcodebuild test + EdgeKernel target coverage"
	@echo ""
	@echo "  Prereqs (in edge-kernel-core): make platform a|i, make download-model <id>"
	@echo "  iOS tests need: cd edge-kernel-core && make platform i"
	@echo "  Default model: $(MODEL_ID); override: make dev a m=gemma-3-1b"
	@echo "  CORE_ROOT=$(CORE_ROOT)"
	@echo ""

.PHONY: _check-core-root
_check-core-root:
	@test -d "$(CORE_ROOT)" || { \
	  echo "edge-kernel-core not found at $(CORE_ROOT)."; \
	  echo "Clone it as a sibling of this repo or set CORE_ROOT=/path/to/edge-kernel-core"; \
	  exit 1; \
	}

.PHONY: dev test clean a i
a:
	@if [ "$(MAKECMDGOALS)" = "a" ]; then \
	  printf '%s\n' "Use: make dev a, make clean a, or make test a" >&2; exit 1; fi

i:
	@if [ "$(MAKECMDGOALS)" = "i" ]; then \
	  printf '%s\n' "Use: make dev i, make clean i, or make test i" >&2; exit 1; fi

clean:
	@_a="$(filter a,$(MAKECMDGOALS))"; _i="$(filter i,$(MAKECMDGOALS))"; \
	if [ -n "$$_a" ] && [ -n "$$_i" ]; then \
	  printf '%s\n' "Specify only one of a or i after clean." >&2; exit 1; \
	fi; \
	if [ -n "$$_a" ]; then $(MAKE) _clean-android-demo; \
	elif [ -n "$$_i" ]; then $(MAKE) _clean-ios-demo; \
	else printf '%s\n' "Use: make clean a  or  make clean i" >&2; exit 1; fi

_clean-android-demo:
	@test -x "$(ANDROID_DIR)/gradlew" || { echo "Missing $(ANDROID_DIR)/gradlew" >&2; exit 1; }; \
	cd "$(ANDROID_DIR)" && ./gradlew ':app:clean' --no-daemon

_clean-ios-demo:
	@test -d "$(IOS_DEMO_PROJECT)" || { echo "Missing $(IOS_DEMO_PROJECT)" >&2; exit 1; }; \
	rm -rf "$(IOS_DEMO_DERIVED)"; \
	xcodebuild clean \
	  -project "$(IOS_DEMO_PROJECT)" \
	  -scheme "$(IOS_DEMO_SCHEME)" \
	  -derivedDataPath "$(IOS_DEMO_DERIVED)" \
	  -destination 'generic/platform=iOS Simulator'

dev: _check-core-root
	@_a="$(filter a,$(MAKECMDGOALS))"; _i="$(filter i,$(MAKECMDGOALS))"; \
	if [ -n "$$_a" ] && [ -n "$$_i" ]; then printf '%s\n' "Specify only one of a or i" >&2; exit 1; fi; \
	if [ -n "$$_a" ]; then \
	  $(MAKE) _check-model-present; \
	  CORE_ROOT="$(CORE_ROOT)" MODEL_ID=$(_EFF_MODEL_ID) MODEL_FILES=$(_EFF_MODEL_FILES) \
	    MODELS_ROOT="$(MODELS_ROOT)" bash "$(CURDIR)/scripts/run-demo-android.sh"; \
	elif [ -n "$$_i" ]; then \
	  $(MAKE) _check-model-present; \
	  CORE_ROOT="$(CORE_ROOT)" MODEL_ID=$(_EFF_MODEL_ID) MODEL_FILES=$(_EFF_MODEL_FILES) \
	    MODELS_ROOT="$(MODELS_ROOT)" bash "$(CURDIR)/scripts/run-demo-ios.sh"; \
	else \
	  $(MAKE) help; \
	  printf '%s\n' "Specify: make dev a  or  make dev i" >&2; \
	  exit 1; \
	fi

# Android tests resolve core from Maven Central and need no core checkout.
# iOS tests still use the local core path until the iOS package moves to the release (M2 T2).
test:
	@_a="$(filter a,$(MAKECMDGOALS))"; _i="$(filter i,$(MAKECMDGOALS))"; \
	if [ -z "$$_a" ] || [ -n "$$_i" ]; then $(MAKE) --no-print-directory _check-core-root || exit 1; fi; \
	_run_a() { CORE_ROOT="$(CORE_ROOT)" bash "$(CURDIR)/scripts/test-android.sh"; }; \
	_run_i() { CORE_ROOT="$(CORE_ROOT)" bash "$(CURDIR)/scripts/test-ios.sh"; }; \
	if [ -n "$$_a" ] && [ -n "$$_i" ]; then \
	  _run_a && _run_i; \
	elif [ -n "$$_a" ]; then \
	  _run_a; \
	elif [ -n "$$_i" ]; then \
	  _run_i; \
	else \
	  _run_a && _run_i; \
	fi

.PHONY: _check-model-present
_check-model-present:
	@set -e; \
	for model_file in $(_EFF_MODEL_FILES); do \
	  model_path="$(MODELS_ROOT)/$(_EFF_MODEL_ID)/$$model_file"; \
	  if [ ! -f "$$model_path" ]; then \
	    echo "Model not found: $$model_path"; \
	    echo "In edge-kernel-core: make download-model $(_EFF_MODEL_ID)"; \
	    exit 1; \
	  fi; \
	done

.DEFAULT_GOAL := help

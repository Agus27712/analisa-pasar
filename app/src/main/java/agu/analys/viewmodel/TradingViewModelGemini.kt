package agu.analys.viewmodel

import agu.analys.ai.GeminiAutoTradeConfig

fun TradingViewModel.setGeminiAutoTradeEnabled(enabled: Boolean) {
    geminiAutoTradeCoordinator.setEnabled(enabled)
}

fun TradingViewModel.updateGeminiAutoTradeConfig(config: GeminiAutoTradeConfig) {
    geminiAutoTradeCoordinator.updateConfig(config)
}

fun TradingViewModel.triggerGeminiAutoTradeNow() {
    geminiAutoTradeCoordinator.triggerNow()
}

fun TradingViewModel.refreshGeminiAutoTradeGuards() {
    geminiAutoTradeCoordinator.refreshModeAndGuards()
}

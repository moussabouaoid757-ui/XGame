package com.xgame;

interface IXGameService {
    void destroy() = 16777114;
    String listGameModes(String packageName);
    String setGameMode(String packageName, String mode);
}
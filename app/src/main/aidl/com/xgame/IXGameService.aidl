package com.xgame;

interface IXGameService {
    void destroy() = 16777114;
    String listGameModes(String packageName) = 1;
    String setGameMode(String packageName, String mode) = 2;
}
package com.xgame;

interface IXGameService {
    void destroy() = 16777114;
    String listGameModes(String packageName) = 1;
    String setGameMode(String packageName, String mode) = 2;
    String readThermalInfo() = 3;
    String startFrameCapture() = 4;
    String readFrameStats(String packageName) = 5;
    String stopFrameCapture() = 6;
}

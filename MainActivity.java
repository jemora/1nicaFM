package com.radio1nicafm.app;

import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(android.os.Bundle savedInstanceState) {
        registerPlugin(RadioPlayerPlugin.class);
        super.onCreate(savedInstanceState);
    }
}

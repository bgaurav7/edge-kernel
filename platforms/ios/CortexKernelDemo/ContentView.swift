//
//  ContentView.swift
//  CortexKernelDemo
//
//  Created by Gaurav Bansal on 13/05/26.
//

import SwiftUI
import CortexKernel

struct ContentView: View {
    var body: some View {
        NavigationStack {
            VStack {
                Image("Logo")
                    .resizable()
                    .scaledToFit()
                    .frame(width: 64, height: 64)
                    .foregroundStyle(Color.accentColor)
                Text("CortexKernel")
                    .font(.title2)
                    .fontWeight(.semibold)
            }
            .padding()
            .navigationTitle("CortexKernel")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .principal) {
                    HStack(spacing: 8) {
                        Image("Logo")
                            .resizable()
                            .scaledToFit()
                            .frame(width: 24, height: 24)
                            .foregroundStyle(Color.accentColor)
                        Text("CortexKernel")
                            .font(.headline)
                    }
                }
            }
        }
    }
}

#Preview {
    ContentView()
}

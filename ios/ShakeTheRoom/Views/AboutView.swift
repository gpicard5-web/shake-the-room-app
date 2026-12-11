import SwiftUI

struct AboutView: View {
    @Environment(ShowStore.self) private var store

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 20) {
                    BandLogo(height: 110).padding(.top, 8)

                    if let photo = store.band.photoURL {
                        AsyncImage(url: photo) { image in
                            image.resizable().scaledToFit()
                        } placeholder: {
                            Rectangle().fill(.white.opacity(0.05)).aspectRatio(16 / 9, contentMode: .fit)
                        }
                        .clipShape(RoundedRectangle(cornerRadius: 14))
                    }

                    if let tagline = store.band.tagline {
                        Text(tagline).font(.title3.bold()).multilineTextAlignment(.center)
                    }

                    Text(store.band.bio)
                        .font(.body)
                        .frame(maxWidth: .infinity, alignment: .leading)

                    VStack(spacing: 10) {
                        ForEach(store.band.links, id: \.self) { link in
                            Link(destination: link.url) {
                                HStack {
                                    Text(link.title).bold()
                                    Spacer()
                                    Image(systemName: "arrow.up.right")
                                }
                                .padding()
                                .background(.white.opacity(0.06), in: RoundedRectangle(cornerRadius: 12))
                            }
                        }
                    }
                }
                .padding()
            }
            .navigationTitle(store.band.name)
            .navigationBarTitleDisplayMode(.inline)
            .refreshable { await store.refresh() }
        }
    }
}

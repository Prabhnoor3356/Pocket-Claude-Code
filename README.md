# Pocket Claude Code

A mobile-first coding companion for working with Claude and other AI models using credentials you provide.

> **Project status:** This repository is currently a documentation and project-setup scaffold. It does not yet contain a working app. Features, supported platforms, providers, and setup instructions will be documented here as they are implemented.

## Vision

Make AI-assisted coding practical on a phone: connect to supported models, work with code in a mobile-friendly interface, and keep users in control of their provider accounts and credentials.

The long-term goal is to support multiple AI providers, but provider access, authentication, and capabilities can differ. An API key for a model provider does not necessarily grant access to a separate coding product or service. Integrations will need to follow each provider's terms and supported authentication methods.

## Security principles

- Never commit API keys, access tokens, private keys, or production secrets.
- Store credentials using platform-provided secure storage where possible; do not treat ordinary app preferences or source code as secure storage.
- Explain what data is sent to each provider and when, before implementing integrations.
- Avoid logging credentials or sensitive prompt and project contents.
- Document provider-specific requirements and limitations clearly.

See [SECURITY.md](SECURITY.md) for reporting security issues. These are project goals, not a claim that an app implementation already exists or that any particular security guarantee is currently met.

## Development

There is no runnable app or build process in this repository yet. Once the application framework and supported platforms are chosen, this section will include prerequisites, installation, configuration, and test commands.

Contributions and ideas are welcome. Please read [CONTRIBUTING.md](CONTRIBUTING.md) first.

## Licensing

This project is licensed under the [MIT License](LICENSE).

## Name and affiliation

“Claude” is a product name associated with Anthropic. This is an independent project and is not affiliated with, endorsed by, or sponsored by Anthropic. The current repository name is descriptive, but a broader name such as **Pocket AI Dev** may better fit a multi-provider product and reduce the impression of official affiliation. Check name availability and trademark considerations before adopting a new public brand.

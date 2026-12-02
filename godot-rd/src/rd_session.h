#pragma once

#include "FrontendGodotModel/FrontendGodotModel.h"
#include "lifetime/LifetimeDefinition.h"
#include "scheduler/SingleThreadScheduler.h"
#include "wire/SocketWire.h"
#include "protocol/Protocol.h"
#include <atomic>
#include <memory>
#include <optional>

using namespace rd;

/**
 * RD does use exception. The issue is that Godot engine does not support them.
 * Meaning a non caught exception will cause Godot to std::terminate.
 */
class RdSession {
	std::optional<LifetimeDefinition> socket_def;
	std::optional<LifetimeDefinition> model_def;
	std::unique_ptr<SingleThreadScheduler> scheduler;
	std::shared_ptr<SocketWire::Server> wire;
	std::atomic_bool client_connected{ false };
	std::unique_ptr<Protocol> protocol;
	static size_t next_id;
	// Id to check if the session hasn't changed from starting a callback to
	// responding to it. Checking the adress is not sufficient since adresses might be reused by the allocator.
	size_t id;

	RdSession() :
		scheduler(nullptr),
		wire(nullptr),
		protocol(nullptr),
		id(next_id++) {
	}

	void start();
	void teardown() noexcept;

public:
	~RdSession() {
		teardown();
	}

	RdSession(RdSession &&) = delete;
	RdSession &operator=(RdSession &&) = delete;

	RdSession(const RdSession &) = delete;
	RdSession &operator=(const RdSession &) = delete;

	static std::unique_ptr<RdSession> create_new_session() noexcept;

	size_t get_id() const {
		return id;
	}

	std::optional<Lifetime> get_model_lifetime() const {
		return model_def ? std::optional(model_def->lifetime) : std::nullopt;
	}

	bool queue(const std::function<void()> &callback) {
		if (!this->scheduler) {
			return false;
		}
		this->scheduler->queue(callback);
		return true;
	}

	template <typename TModel, typename TConfigure>
	bool bind_model(TModel &model, TConfigure configure) {
		if (!scheduler || !model_def || !protocol) {
			return false;
		}

		auto lifetime = model_def->lifetime;
		auto *protocol_ptr = protocol.get();

		scheduler->queue([
					model_ptr = &model,
					lifetime,
					protocol_ptr,
					configure = std::move(configure)
				]() mutable {
					model_ptr->connect(lifetime, protocol_ptr);
					configure(*model_ptr, lifetime);
				});
		return true;
	}

	void set_connection_callback(const std::function<void(bool is_connected)> &callback);

	bool is_client_connected() const {
		return client_connected.load();
	}

	uint16_t get_port() const {
		return wire ? wire->port : 0;
	}
};

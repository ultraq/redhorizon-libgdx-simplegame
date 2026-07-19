/*
 * Copyright 2026, Emanuel Rabina (http://www.ultraq.net.nz/)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package nz.net.ultraq.simplegame

import nz.net.ultraq.redhorizon.engine.physics.MovementNode
import nz.net.ultraq.redhorizon.engine.scripts.Script
import nz.net.ultraq.redhorizon.engine.scripts.ScriptNode
import nz.net.ultraq.redhorizon.graphics.Camera
import nz.net.ultraq.redhorizon.graphics.Sprite
import nz.net.ultraq.redhorizon.scenegraph.Node
import static nz.net.ultraq.redhorizon.runtime.ScopedValues.RESOURCE_MANAGER

import org.joml.Vector3f
import static org.lwjgl.glfw.GLFW.*

/**
 * The player object.
 *
 * @author Emanuel Rabina
 */
class Bucket extends Node<Bucket> {

	final int width
	final int height

	Bucket() {

		var resourceManager = RESOURCE_MANAGER.get()
		var bucketImage = resourceManager.loadImage('bucket.png')
		width = bucketImage.width
		height = bucketImage.height
		addChild(new Sprite(bucketImage))
		addChild(new MovementNode(400f))
		addChild(new ScriptNode(BucketScript))
	}

	static class BucketScript extends Script<Bucket> {

		private MovementNode movement
		private final Vector3f worldCursorPosition = new Vector3f()

		@Override
		void init() {

			movement = node.find(MovementNode)
		}

		@Override
		void update(float delta) {

			var movement = node.find(MovementNode)
			if (input.keyPressed(GLFW_KEY_LEFT)) {
				movement.vector.x = -1f
			}
			else if (input.keyPressed(GLFW_KEY_RIGHT)) {
				movement.vector.x = 1f
			}
			else {
				movement.vector.x = 0f
			}

			if (input.mouseButtonPressed(GLFW_MOUSE_BUTTON_LEFT)) {
				var camera = node.scene.find(Camera)
				var cursorPosition = input.cursorPosition()
				camera.unproject(cursorPosition.x(), cursorPosition.y(), worldCursorPosition)
				node.translate(worldCursorPosition.x - node.position.x() as float, 0, 0)
			}
		}
	}
}

/*
 * Copyright 2025, Emanuel Rabina (http://www.ultraq.net.nz/)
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

import nz.net.ultraq.redhorizon.audio.AudioDevice
import nz.net.ultraq.redhorizon.audio.Music
import nz.net.ultraq.redhorizon.audio.Sound
import nz.net.ultraq.redhorizon.graphics.Camera
import nz.net.ultraq.redhorizon.graphics.Framebuffer
import nz.net.ultraq.redhorizon.graphics.Image
import nz.net.ultraq.redhorizon.graphics.Sprite
import nz.net.ultraq.redhorizon.graphics.Window
import nz.net.ultraq.redhorizon.graphics.imgui.DebugOverlay
import nz.net.ultraq.redhorizon.graphics.opengl.BasicShader
import nz.net.ultraq.redhorizon.input.InputEventHandler
import nz.net.ultraq.redhorizon.runtime.Application
import nz.net.ultraq.redhorizon.runtime.Runtime
import nz.net.ultraq.redhorizon.runtime.utilities.VersionReader
import nz.net.ultraq.redhorizon.scenegraph.Scene
import static nz.net.ultraq.redhorizon.runtime.ScopedValues.RESOURCE_MANAGER

import org.joml.primitives.Rectanglef
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import picocli.CommandLine
import picocli.CommandLine.Command

import java.util.concurrent.Callable

/**
 * Entry point to the simple game example.
 *
 * @author Emanuel Rabina
 */
@Command(name = 'libgdx-simple-game')
class SimpleGame extends Application implements Callable<Integer> {

	private static final Logger logger = LoggerFactory.getLogger(SimpleGame)

	static void main(String[] args) {
		System.exit(new CommandLine(new SimpleGame()).execute(args))
	}

	private static final int WORLD_WIDTH = 800
	private static final int WORLD_HEIGHT = 500
	private static final int DROP_WIDTH = 100
	private static final int DROP_HEIGHT = 100
	private static final float DROP_SPEED = 200f

	// Engine/module objects
	private Window window
	private BasicShader shader
	private Framebuffer sceneFramebuffer
	private AudioDevice audioDevice
	private InputEventHandler inputEventHandler

	// Scene objects
	private Camera camera
	private Image dropImage
	private Sprite background
	private Sprite bucket
	private final Rectanglef bucketArea = new Rectanglef()
	private final List<Tuple2<Sprite, Rectanglef>> drops = []
	private float dropTimer
	private Music music
	private Sound dropSound
	private DebugOverlay debugOverlay

	SimpleGame() {

		super('libGDX Simple Game', new VersionReader('simplegame.properties').read())
	}

	@Override
	Integer call() {

		return new Runtime(this)
			.withLwjglStackSize(20480)
			.withAudioMasterVolume(0.25f)
			.withWindowWidth(800)
			.withWindowHeight(500)
			.execute()
	}

	@Override
	Scene configureScene(Scene scene) {

		var resourceManager = RESOURCE_MANAGER.get()

		return scene
			.addChild(new Sprite(resourceManager.loadImage('background.png')))
			.addChild(resourceManager.loadMusic('music.mp3')
				.withLooping(true)
				.withVolume(0.5))
			.addChild(new Bucket()
				.translate(0f, -350f))
			.addChild(new DropSpawner())
	}

	/**
	 * Perform the game logic.
	 */
	private void logic(float delta) {

		// Clamp the bucket to the screen
		var bucketPosition = bucket.position
		if (bucketPosition.x() < BUCKET_WIDTH / 2) {
			bucket.setPosition(BUCKET_WIDTH / 2, bucketPosition.y(), bucketPosition.z())
		}
		else if (bucketPosition.x() > WORLD_WIDTH - BUCKET_WIDTH / 2) {
			bucket.setPosition(WORLD_WIDTH - BUCKET_WIDTH / 2, bucketPosition.y(), bucketPosition.z())
		}

		// Create a new drop every 1 second
		dropTimer += delta
		if (dropTimer > 1) {
			var dropX = Math.random() * (WORLD_WIDTH - DROP_WIDTH) + DROP_WIDTH / 2 as float
			var dropY = WORLD_HEIGHT + DROP_HEIGHT / 2 as float
			var drop = new Sprite(dropImage)
				.translate(dropX, dropY)
			var dropArea = new Rectanglef().setMin(0, 0).setLengths(DROP_WIDTH, DROP_HEIGHT)
				.translate(dropX - DROP_WIDTH / 2 as float, dropY - DROP_HEIGHT / 2 as float)
			drops << new Tuple2(drop, dropArea)
			dropTimer -= 1
		}

		for (var iterator = drops.listIterator(); iterator.hasNext();) {
			var dropTuple = iterator.next()
			var (drop, dropArea) = dropTuple

			// Move drops down the screen
			var dropMove = -DROP_SPEED * delta as float
			drop.translate(0, dropMove)
			dropArea.translate(0, dropMove)

			// Check if this drop has been collected by the bucket
			bucketArea.setMin(bucketPosition.x(), bucketPosition.y()).setLengths(BUCKET_WIDTH, BUCKET_HEIGHT)
				.translate(-BUCKET_WIDTH / 2, -BUCKET_HEIGHT / 2)
			if (bucketArea.intersectsRectangle(dropArea)) {
				logger.debug('Drop collected!')
				dropSound.play()
				iterator.remove()
				drop.close()
			}

			// Check if the drop is no longer visible
			else if (drop.position.y() < -DROP_HEIGHT) {
				logger.debug('Drop no longer visible')
				iterator.remove()
				drop.close()
			}
		}
	}

	/**
	 * Draw the game objects to the screen.
	 */
	private void render() {

		window.useRenderPipeline()
			.scene { ->
				sceneFramebuffer.useFramebuffer { ->
					shader.useShader { shaderContext ->
						camera.render(shaderContext)
						background.render(shaderContext)
						bucket.render(shaderContext)
						drops.each { dropTuple ->
							var (drop, _) = dropTuple
							drop.render(shaderContext)
						}
					}
				}
				return sceneFramebuffer
			}
			.ui(false) { imGuiContext ->
				debugOverlay.render(imGuiContext)
			}
			.end()

		music.update()
	}
}
